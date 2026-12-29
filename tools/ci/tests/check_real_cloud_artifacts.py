"""Local compare/stage regression using two *already built* real Guarly DEX jars.

This intentionally does not contact GitHub/R2 or recompile the application.
Supply the baseline and declarative-data-only changed jars from the real Gradle build.
The isolated Git history models the changed asset; production comparator,
canonicalization, real DEX inspection and R2 stage logic are executed.
"""
import argparse
import hashlib
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
from unittest.mock import patch
import zipfile

sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
import cloud_release as cloud
from verify_cloud_layout import inspect_module, inspect_host
from test_cloud_release import Repo, IsolatedR2, module

DEFAULT_ASSET="guarly-cloud/home-visuals.json"


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--baseline",required=True)
    parser.add_argument("--changed",required=True)
    parser.add_argument("--host",help="Optional real local host APK or release DEX directory")
    parser.add_argument("--asset",default=DEFAULT_ASSET,
                        help="Declarative JSON entry to compare; defaults to Home visuals")
    args=parser.parse_args()
    if not cloud.DATA_ENTRY.fullmatch(args.asset):
        parser.error("--asset must be a permitted guarly-cloud JSON entry")
    asset=args.asset
    baseline,changed=Path(args.baseline).resolve(),Path(args.changed).resolve()
    with tempfile.TemporaryDirectory() as temp:
        drive=Path(temp)
        before,after=drive/"baseline.jar",drive/"changed.jar"
        sha0,size0=cloud.verify_jar(baseline,before)
        sha1,size1=cloud.verify_jar(changed,after)
        if sha0==sha1:
            raise RuntimeError("Actual data change did not change compiled artifact bytes")
        ui0,ui1=inspect_module(before,"ui-shell"),inspect_module(after,"ui-shell")
        if ui0.classes!=ui1.classes or ui0.references!=ui1.references:
            raise RuntimeError("The claimed data-only update changed compiled class/type set")
        with zipfile.ZipFile(before) as a,zipfile.ZipFile(after) as b:
            json0,json1=a.read(asset),b.read(asset)
            if json0==json1:
                raise RuntimeError("The claimed configuration data didn't change")
            dex0={n:hashlib.sha256(a.read(n)).hexdigest() for n in a.namelist() if cloud.DEX_ENTRY.fullmatch(n)}
            dex1={n:hashlib.sha256(b.read(n)).hexdigest() for n in b.namelist() if cloud.DEX_ENTRY.fullmatch(n)}
            if dex0!=dex1:
                raise RuntimeError("A data-only change also changed D8 bytecode; investigate compiler determinism")
        if args.host:
            inspect_host(args.host,ui0.classes,ui0.references)
            inspect_host(args.host,ui1.classes,ui1.references)
        repo_root=drive/"repo";repo_root.mkdir()
        repo=Repo(repo_root)
        ui=module(name="Guarly UI")
        asset_path=repo_root/"cloud-ui/src/main/cloudAssets"/asset
        asset_path.parent.mkdir(parents=True,exist_ok=True)
        asset_path.write_bytes(json0)
        base=repo.commit("Actual baseline configuration asset",[ui])
        host=base.host_contract()
        old=[cloud.descriptor(ui,sha0,size0)]
        bucket=IsolatedR2()
        bucket.stage(sha0,size0,before)
        asset_path.write_bytes(json1)
        next_tree=repo.commit("Actual configuration asset changed",[ui])
        registry,reuse,build,removed=cloud.compare_trees(base,base,next_tree,host,old,old)
        if (reuse,build,removed)!=({},["ui-shell"],[]):
            raise RuntimeError("Actual same-base data change did not rebuild exactly UI module")
        path=repo_root/ui["artifact"];path.parent.mkdir(parents=True,exist_ok=True)
        real_run=subprocess.run
        gradle_fixture="guarly-proof-already-compiled"
        compiles=[]
        def compiled(args,**kwargs):
            if args[0] != gradle_fixture:
                return real_run(args,**kwargs)
            compiles.append(args)
            shutil.copyfile(changed,path)
            return subprocess.CompletedProcess(args,0)
        with patch.object(cloud.subprocess,"run",side_effect=compiled):
            # Represent only the Gradle invocation by an already built artifact.
            # AAPT2, DEX inspection and any other subprocess remain real.
            new=cloud.compile_modules(repo_root,registry,reuse,build,bucket,
                                      gradle=gradle_fixture,inspect=inspect_module)
            assert len(compiles)==1
            assert new==[cloud.descriptor(ui,sha1,size1)]
            assert bucket.puts==2
            registry,reuse,build,removed=cloud.compare_trees(base,next_tree,next_tree,host,old,new)
            assert not build and not removed
            repeat=cloud.compile_modules(repo_root,registry,reuse,build,bucket,
                                         gradle=gradle_fixture,inspect=inspect_module)
            assert len(compiles)==1
            assert repeat==new and bucket.puts==2
        print(f"PASS actual same-base cloud configuration: identical DEX {len(dex0)}, changed {asset}, baseline {sha0}, new {sha1}")
        print("PASS 1 new module PUT, unchanged repeat 0 PUT and 0 Gradle invocations; actual DEX class/runtime type validation")
        if args.host:
            print("PASS actual host DEX excludes module implementation and satisfies runtime type closure")


if __name__=="__main__":
    main()
