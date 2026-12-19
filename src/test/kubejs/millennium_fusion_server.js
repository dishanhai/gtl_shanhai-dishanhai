// Isolated GTL server_scripts fixture. Check the final table after the pack has applied
// its duration multiplier. The KubeJS recipe-building event is too early for this test.
;(function () {
    const Types = Java.loadClass('com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes')
    const GT = Java.loadClass('com.gregtechceu.gtceu.common.data.GTRecipeTypes')
    const FluidCap = Java.loadClass('com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability')
    const Id = Java.loadClass('net.minecraft.resources.ResourceLocation')
    const List = Java.loadClass('java.util.ArrayList')
    const Fluids = Java.loadClass('net.minecraft.core.registries.BuiltInRegistries').FLUID

    function verify(condition, id, reason) {
        if (!condition) throw new Error(id + ' ' + reason)
    }

    function fluid(ingredient) {
        return String(Fluids.getKey(ingredient.getStacks()[0].getFluid()))
    }

    let checked = false
    ServerEvents.tick(event => {
        if (checked) return
        checked = true
        let manager = event.server.getRecipeManager()
        let sources = new List(manager.getAllRecipesFor(GT.FUSION_RECIPES))
        let targets = new List(manager.getAllRecipesFor(Types.MILLENNIUM_SYNTHESIS))
        verify(!sources.isEmpty(), 'fusion', 'empty source table')
        for (let i = 0; i < sources.size(); i++) {
            let original = sources.get(i)
            let id = 'gt_shanhai:millennium_synthesis/fusion/' + String(original.id).replace(':', '/')
            let copy = manager.byKey(new Id(id)).orElse(null)
            verify(copy && targets.contains(copy), id, 'missing stellar synthesis batch')
            verify(original.duration - copy.duration == 0, id, 'duration changed')
            verify(copy.tickInputs.isEmpty() && !copy.data.contains('eu_to_start'), id, 'unexpected electricity')
            let meu = Math.floor(original.data.getLong('eu_to_start') / 1000000)
            let tier = meu > 1280 ? 4 : meu > 640 ? 3 : meu > 320 ? 2 : meu > 160 ? 1 : 0
            let input = new List(copy.getInputContents(FluidCap.CAP))
            let originalInput = new List(original.getInputContents(FluidCap.CAP))
            verify(input.size() == originalInput.size() + 1, id, 'unexpected input count')
            let fuel = input.get(0).content
            verify(fluid(fuel) == 'gtceu:helium_plasma' && fuel.getAmount() - (4096 << tier) == 0, id, 'fuel')
            for (let j = 0; j < originalInput.size(); j++) {
                let a = originalInput.get(j).content, b = input.get(j + 1).content
                verify(fluid(a) == fluid(b) && a.getAmount() - b.getAmount() == 0, id, 'changed reactant')
            }
            let output = new List(copy.getOutputContents(FluidCap.CAP))
            verify(output.size() == 2, id, 'unexpected output count')
            let product = new List(original.getOutputContents(FluidCap.CAP)).get(0).content
            let main = output.get(0).content, raw = output.get(1).content
            verify(fluid(main) == fluid(product) && main.getAmount() - 2 * product.getAmount() == 0, id, 'main product')
            verify(fluid(raw) == 'gtceu:raw_star_matter_plasma' && raw.getAmount() - (16 << tier) == 0, id, 'byproduct')
        }
        console.info('[MillenniumFusion] PASS ' + sources.size())
    })
})()
