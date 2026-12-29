from __future__ import annotations

from pathlib import Path, PurePosixPath
import unicodedata
import native_release as native
import apk_catalog as catalog


def safe_cloud_path(value, allow_dir=False):
    from cloud_release import CLOUD_PATH
    if not isinstance(value, str) or not value or "\\" in value:
        return False
    s = value[:-1] if allow_dir and value.endswith("/") else value
    parts = PurePosixPath(s).parts
    return bool(CLOUD_PATH.fullmatch(s) and all(p not in (".","..") for p in parts)
                and str(PurePosixPath(s)) == s)


def parse_registry(document):
    from cloud_release import (
        CloudError, DESCRIPTOR_FIELDS, MODULE_ID, NATIVE_ABI, NATIVE_ABIS, TASK, order_modules,
        safe_cloud_path,
    )
    if not isinstance(document, dict) or set(document) != {"schemaVersion","modules"} or document["schemaVersion"] != 1:
        raise CloudError("Unsupported cloud registry")
    modules = document["modules"]
    if not isinstance(modules, list) or not 1 <= len(modules) <= 256:
        raise CloudError("Cloud registry has no complete module set")
    result = {}
    for module in modules:
        if not isinstance(module, dict) or set(module) != set(DESCRIPTOR_FIELDS) | {"sourcePaths","task","artifact"}:
            raise CloudError("Invalid module registry entry")
        i, name, kind = module["id"], module["name"], module["kind"]
        if not isinstance(i, str) or not MODULE_ID.fullmatch(i) or i in result:
            raise CloudError("Invalid or duplicate module identity")
        if not isinstance(name, str) or not 1 <= len(name.encode("utf-16-le",errors="surrogatepass"))//2 <= 100 or name != name.strip() or any(unicodedata.category(c) in ("Cc","Cs") for c in name):
            raise CloudError("Invalid friendly module name")
        if kind not in ("dex-jar", "native-zip"):
            raise CloudError("Unsupported cloud module type")
        min_sdk = module["minSdk"]
        abis = module["abis"]
        if (type(min_sdk) is not int or min_sdk != 24 or not isinstance(abis, list) or
                any(not isinstance(a, str) or a not in NATIVE_ABI for a in abis) or len(abis) != len(set(abis)) or
                (kind == "dex-jar" and abis) or (kind == "native-zip" and not abis)):
            raise CloudError("Cloud module ABI inventory is incompatible with the declared artifact type")
        if i==catalog.MODULE_ID and (kind!="native-zip" or sorted(abis)!=NATIVE_ABIS or module["dependencies"]):
            raise CloudError("Security engine requires its standalone four-ABI native inventory")
        if i == "ui-shell" and kind != "dex-jar":
            raise CloudError("The essential UI module must contain DEX")
        deps = module["dependencies"]
        if not isinstance(deps, list) or any(not isinstance(d,str) or not MODULE_ID.fullmatch(d) for d in deps) or len(set(deps)) != len(deps):
            raise CloudError("Invalid module dependencies")
        paths = module["sourcePaths"]
        if not isinstance(paths,list) or not paths or any(not safe_cloud_path(p,True) for p in paths) or len(set(paths)) != len(paths):
            raise CloudError("Module sources must be inside declared cloud-only project directories")
        task, artifact = module["task"], module["artifact"]
        if not isinstance(task,str) or not TASK.fullmatch(task) or not safe_cloud_path(artifact) or not artifact.endswith(".jar" if kind == "dex-jar" else ".zip"):
            raise CloudError("Invalid cloud Gradle task/output")
        project = task.split(":")[1]
        if not artifact.startswith(project+"/build/outputs/cloud/") or any(not p.startswith(project+"/") for p in paths):
            raise CloudError("Cloud module must build from its own project and write its declared output")
        result[i] = dict(module,abis=sorted(abis),dependencies=sorted(deps))
    order_modules(result)
    if catalog.MODULE_ID in result:
        native_features = result.get("native-features")
        if (catalog.MODULE_ID not in result["ui-shell"]["dependencies"] or not native_features or
                native_features["kind"] != "native-zip" or catalog.MODULE_ID not in native_features["dependencies"]):
            raise CloudError("UI and native features must directly depend on the security engine")
    return result


def order_modules(modules):
    from cloud_release import CloudError

    ordered, visiting, done = [], set(), set()

    def visit(i):
        if i in visiting:
            raise CloudError("Circular cloud module dependency")
        if i in done:
            return
        if i not in modules:
            raise CloudError("Missing dependency in cloud registry")
        visiting.add(i)
        for dep in sorted(modules[i]["dependencies"]):
            visit(dep)
        visiting.remove(i)
        done.add(i)
        ordered.append(i)

    if "ui-shell" not in modules:
        raise CloudError("The essential UI module is missing")
    visit("ui-shell")
    if len(done) != len(modules):
        raise CloudError(
            "Cloud registry must contain only the essential UI dependency closure"
        )
    return ordered


def source_fingerprints(tree, registry):
    from cloud_release import (
        ARTIFACT_INSPECTOR, ARTIFACT_TOOL, ENCRYPTION_TOOL, MEMBER_INSPECTOR, SDK_INSPECTOR,
        fingerprint, order_modules,
    )
    results = {}
    for i in order_modules(registry):
        definition = registry[i]
        inputs={"registry": definition, "inputs": tree.inputs(definition["sourcePaths"]),
                "artifactTool":tree.files.get(ARTIFACT_TOOL),"artifactInspector":tree.files.get(ARTIFACT_INSPECTOR),
                "memberInspector":tree.files.get(MEMBER_INSPECTOR),"sdkInspector":tree.files.get(SDK_INSPECTOR),
                "dependencies": [[d,results[d]] for d in sorted(definition["dependencies"])]}
        # Split release tooling is part of the same immutable build input.
        # Trees from before the split retain the original fingerprint format.
        helpers = {name: blob for name, blob in tree.files.items()
                   if name.startswith("tools/ci/cloud_release_") and name.endswith(".py")}
        if helpers:
            inputs["artifactToolParts"] = helpers
        if ENCRYPTION_TOOL in tree.files:
            inputs["encryptionTool"]=tree.files[ENCRYPTION_TOOL]
        if native.REGISTRY in tree.files and i=="ui-shell":
            # AAPT2 copies these shared host fonts into the UI JAR. They are
            # local patch slots too, so no host-contract change forces a rebuild.
            inputs["localSharedResources"]=tree.inputs(sorted(native.FONT_PATHS.values()))
        results[i]=fingerprint(inputs)
    return results
