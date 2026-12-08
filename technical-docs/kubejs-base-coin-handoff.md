# Pack item handoff: Forge 1.20.1

The native registry now owns fourteen original `dishanhai:*` items: the eight base GT coins and the six gravity/neutron-star components. Item IDs, rarity, stack limits, names, tooltip markup, model texture paths and animation metadata are unchanged. Shop, recipe, tag, save, and other script logic is not migrated here. Higher-tier coins and script-dependent items stay in KubeJS.

| GTSH / pack combination | Registration owner |
| --- | --- |
| New GTSH with the updated pack or no startup script | Java |
| New GTSH with legacy pack | KubeJS owns IDs it declares; Java registers the rest |
| Old GTSH | Keep or restore the original pack startup script |

The supported Forge KubeJS registry fills its startup builder table before Forge's registration event. The Java hook only skips an actual KubeJS declaration eligible for registration, or an already registered Forge ID, so it does not depend on which listener fires first. Native items remain on the KubeJS tab when present, otherwise they appear in the GTSH tab.

## Update the pack, not the original script

Produce a separate copy:

```
python src/test/fixtures/pack-gt-coins/migrate_pack_items.py "original/山海的物品注册.js" "new/kubejs/startup_scripts/山海的物品注册.js"
```

The tool removes the fourteen definitions and their legacy tooltip lines from their three verified sections. It does not keep fallback definitions in the new script. Replace the script in the **new pack only**, install the new GTSH JAR on both sides and fully restart. Keep the original outside `startup_scripts`; reverting to the old GTSH JAR also requires the original script. Customized sections are rejected instead of being silently removed.

## Verification

`PackMigratedItemsTest` covers all 16,384 legacy ownership subsets and confirms names, model/texture paths, rarity, stack limits, and animation sidecars. To check a real registry in a clean Forge 1.20.1 fixture, copy `src/test/fixtures/pack-gt-coins/registry_probe.js` into the fixture startup folder, replace its test placeholders, and read the `[GTSH_ITEM_QA]` result. Remove the probe before shipping.
