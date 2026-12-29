from __future__ import annotations

import json
from pathlib import Path, PurePosixPath
import native_release as native


class Tree:
    def __init__(self, root, revision):
        from cloud_release import CloudError, HOST_PREFIXES, SHA, run_git
        if revision != "HEAD" and not SHA.fullmatch(revision):
            raise CloudError("Invalid source revision")
        self.root = Path(root)
        self.commit = run_git(root, "rev-parse", "--verify", revision + "^{commit}").decode().strip()
        if not SHA.fullmatch(self.commit):
            raise CloudError("Source commit could not be identified")
        self.files = {}
        for row in run_git(root, "ls-tree", "-r", "-z", self.commit).split(b"\0"):
            if not row:
                continue
            meta, path = row.split(b"\t", 1)
            mode, kind, oid = meta.decode("ascii").split()
            name = path.decode("utf-8")
            if kind == "blob":
                self.files[name] = (mode, oid)
            elif any(name == p or name.startswith(p) for p in HOST_PREFIXES):
                raise CloudError("Host includes an unsupported Git object")

    def registry(self):
        from cloud_release import NeedsOb, REGISTRY, parse_registry, run_git
        if REGISTRY not in self.files:
            raise NeedsOb("The selected OB source does not contain the cloud registry")
        return parse_registry(json.loads(run_git(self.root, "show", f"{self.commit}:{REGISTRY}")))

    def inputs(self, paths):
        from cloud_release import CloudError
        selected = {}
        for path in paths:
            covered = {name: value for name, value in self.files.items()
                       if name == path or (path.endswith("/") and name.startswith(path))}
            if not covered:
                raise CloudError(f"No tracked module inputs for {path}")
            if any(mode not in ("100644", "100755") for mode, _ in covered.values()):
                raise CloudError("Module inputs must be regular tracked files")
            selected.update(covered)
        return sorted((name, *meta) for name, meta in selected.items())

    def host_contract(self):
        # Exclude versionCode/name injected by CI, build outputs and cloud-only
        # sources. Actual install identity (APK SHA/cert/version) is verified
        # separately by the Worker. The host includes R ids, proguard/ABI, Gradle
        # tool/dependencies, signing public keys and Android native source.
        from cloud_release import CloudError, HOST_EXACT, HOST_PREFIXES, fingerprint
        patch_slots = native.REGISTRY in self.files
        startup_slot = patch_slots and native.startup_registered(self)
        signals_slot = patch_slots and native.signals_registered(self)
        # V2 excludes only implementations the installed loader explicitly
        # supports. The registry itself is immutable host contract metadata.
        records = sorted((name, *meta) for name, meta in self.files.items()
                         if (name in HOST_EXACT or name.startswith(HOST_PREFIXES) or name==native.REGISTRY)
                         and not (patch_slots and native.eligible_source(name,startup_slot,signals_slot)))
        if not records or not any(name == "app/build.gradle.kts" for name, *_ in records):
            raise CloudError("Native host source is missing")
        return fingerprint({"schema":"guarly-host-v2" if patch_slots else "guarly-host-v1","files":records})


def compare_trees(
    base, prior, head, host_contract, base_modules, prior_modules
):
    from cloud_release import (
        NeedsOb,
        order_modules,
        source_encryption_version,
        source_fingerprints,
        validate_previous,
    )

    if any(
        tree.host_contract() != host_contract for tree in (base, prior, head)
    ):
        raise NeedsOb(
            "Native host source or build contract changed; a new OB is required"
        )
    base_reg, prior_reg, head_reg = (
        base.registry(),
        prior.registry(),
        head.registry(),
    )
    # Old released hosts only understand DEX modules. The first native bundle
    # must be part of the new host's signed baseline; a registry-only change
    # may not send the incompatible type to an older OB.
    native_inventory = lambda registry: {
        i: tuple(item["abis"])
        for i, item in registry.items()
        if item["kind"] == "native-zip"
    }
    native_base = native_inventory(base_reg)
    if not native_base and native_inventory(head_reg):
        raise NeedsOb(
            "The released OB does not support protected native archives"
        )
    if (
        native_inventory(prior_reg) != native_base
        or native_inventory(head_reg) != native_base
    ):
        raise NeedsOb("The released OB requires its native feature inventory")
    versions = [source_encryption_version(tree) for tree in (base, prior, head)]
    if any(value != versions[0] for value in versions):
        raise NeedsOb("Installed module encryption contract changed")
    baseline = validate_previous(base_modules, base_reg, versions[0])
    previous = validate_previous(prior_modules, prior_reg, versions[0])
    base_fps, prior_fps, head_fps = (
        source_fingerprints(t, r)
        for t, r in ((base, base_reg), (prior, prior_reg), (head, head_reg))
    )
    # Prefer the current revision. A source-identical reversion to the original
    # baseline can reuse its known artifact as well, not recompile an old module.
    reuse, build = {}, []
    for i in order_modules(head_reg):
        if prior_fps.get(i) == head_fps[i]:
            reuse[i] = previous[i]
        elif base_fps.get(i) == head_fps[i]:
            reuse[i] = baseline[i]
        else:
            build.append(i)
    return head_reg, reuse, build, sorted(set(prior_reg) - set(head_reg))
