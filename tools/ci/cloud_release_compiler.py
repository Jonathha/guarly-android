from __future__ import annotations

from pathlib import Path, PurePosixPath
import subprocess
import tempfile
import cloud_encryption as encryption


def compile_modules(
    root, registry, reuse, build, r2, gradle="gradle",
    inspect=None, inspect_host=None, inspect_host_abi=None,
    audit_reused_change=False, encryption_version=None, run_tests=True,
):
    from cloud_release import (
        CloudError, MissingObject, ObservedModule, descriptor, gradle_environment,
        inspect_native_zip, order_modules, validate_class_set, validate_set_size,
        verify_jar, verify_native_zip,
    )

    if encryption_version is not None:
        if type(encryption_version) is not int or encryption_version != encryption.VERSION:
            raise CloudError("Unsupported cloud module encryption version")
        encryption.master_key()
    for reused in reuse.values():
        if (encryption_version is None and "encrypted" in reused) or (
            encryption_version is not None
            and (type(reused.get("encrypted")) is not int or reused["encrypted"] != encryption_version)
        ):
            raise CloudError("Cannot reuse a different module encryption representation")
    encryption_args = {"encrypted": encryption_version} if encryption_version else {}
    if inspect_host is not None and inspect_host_abi is not None:
        raise CloudError("Choose a single installed host inspection")
    if inspect_host_abi is not None and inspect is None:
        raise CloudError("Cloud member audit requires observed artifact definitions")
    output = dict(reuse)
    repairs = {}
    observed = {}

    def observe(path, i):
        item = registry[i]
        if item["kind"] == "native-zip":
            paths = inspect_native_zip(path, item["abis"], i)
            observed[i] = ObservedModule(set(), set(), set(), {}, set(), paths)
        elif inspect is not None:
            observed[i] = inspect(path, i)

    def inspect_selected():
        class_set, references = validate_class_set(observed)
        if inspect_host_abi is not None:
            if set(observed) != set(output) or not all(isinstance(v, ObservedModule) for v in observed.values()):
                raise CloudError("Cloud member audit requires every selected module")
            inspect_host_abi(class_set, references, observed)
        elif inspect_host is not None:
            inspect_host(class_set, references)

    for i, item in reuse.items():
        try:
            r2.stage(
                item["sha256"],
                item["sizeBytes"],
                inspect=((lambda copy, i=i: observe(copy, i)) if inspect or item["kind"] == "native-zip" else None),
                **encryption_args
            )
        except MissingObject:
            # Recreate missing immutable content only if identical to the
            # already published descriptor. Never overwrite corrupted content.
            repairs[i] = item
    selected = set(build) | set(repairs)
    build = [i for i in order_modules(registry) if i in selected]
    if build:
        tasks = list(dict.fromkeys(registry[i]["task"] for i in build))
        for i in build:
            artifact = root / registry[i]["artifact"]
            if artifact.is_symlink():
                raise CloudError("Unexpected symlink in declared module output")
        # The OB build can explicitly skip JVM tests; standalone cloud updates
        # retain them by default. Artifact and host checks always run.
        test_tasks = [":app:testDebugUnitTest", ":cloud-ui:testReleaseUnitTest"] if run_tests else []
        subprocess.run(
            [gradle, "--no-daemon", *test_tasks, *tasks],
            cwd=root,
            env=gradle_environment(),
            check=True,
        )
        with tempfile.TemporaryDirectory() as directory:
            staged = {}
            for i in build:
                item = registry[i]
                artifact = root / item["artifact"]
                if not artifact.resolve().is_relative_to(root.resolve()):
                    raise CloudError("Module artifact escapes checkout")
                is_native = item["kind"] == "native-zip"
                cleaned = Path(directory) / (i + (".zip" if is_native else ".jar"))
                sha, size = (
                    verify_native_zip(artifact, cleaned, item["abis"], i)
                    if is_native
                    else verify_jar(artifact, cleaned)
                )
                observe(cleaned, i)
                computed = descriptor(item, sha, size, encryption_version)
                if i in repairs and computed != repairs[i]:
                    raise CloudError("Rebuilt missing artifact does not match its published digest")
                output[i] = computed
                staged[i] = cleaned
            validate_set_size(output.values())
            inspect_selected()
            for i, cleaned in staged.items():
                item = output[i]
                if item["kind"] == "native-zip":
                    r2.stage(
                        item["sha256"],
                        item["sizeBytes"],
                        cleaned,
                        inspect=lambda copy, i=i: observe(copy, i),
                        content_type="application/zip",
                        **encryption_args
                    )
                else:
                    r2.stage(item["sha256"], item["sizeBytes"], cleaned, **encryption_args)
    if not build and audit_reused_change:
        # A revision may revert/remove modules using already-known bytes. It is
        # still a changed publication, not a descriptor-identical no-op.
        inspect_selected()
    validate_class_set(observed)
    validate_set_size(output.values())
    return [output[i] for i in sorted(output)]
