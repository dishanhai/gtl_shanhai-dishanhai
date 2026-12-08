// Test only: replace __GTSH_QA_COIN_OWNER__ with java or legacy.
StartupEvents.postInit(function () {
    // The isolated harness replaces this token in the fixture copy.
    var expected = "__GTSH_QA_COIN_OWNER__";
    if (expected !== 'java' && expected !== 'legacy') {
        throw new Error('[GTSH_ITEM_QA] Expected a java or legacy fixture');
    }
    var entries = ['copper_coin', 'cupronickel_coin', 'silver_coin', 'gold_coin', 'platinum_coin', 'osmium_coin', 'naquadah_coin', 'neutronium_coin', 'gravitational_medium', 'gravitational_antenna', 'gravitational_vibration_string', 'artificial_neutron_star', 'strong_interaction_droplet', 'gravitational_lens'];
    var ids = [];
    for (var i = 0; i < entries.length; i++) {
        var id = 'dishanhai:' + entries[i];
        var stack = Item.of(id);
        var limit = entries[i] === "strong_interaction_droplet" ? 16 : 64;
        var actual = String(stack.getItem().getClass().getName());
        var expectedClass = expected === 'java'
            ? 'com.dishanhai.gt_shanhai.common.item.PackMigratedItems$MigratedItem'
            : 'dev.latvian.mods.kubejs.item.custom.BasicItemJS';
        if (String(stack.id) !== id || stack.isEmpty() || stack.maxStackSize !== limit || actual !== expectedClass) {
            throw new Error('[GTSH_ITEM_QA] ' + id + ': got ' + stack.id + ' / ' + stack.maxStackSize + ' / ' + actual);
        }
        ids.push(id);
    }
    console.info('[GTSH_ITEM_QA] PASS ' + expected + ' registered=' + ids.join(',') + ' original stack limits preserved');
});
