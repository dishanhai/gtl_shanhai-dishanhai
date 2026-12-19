// Isolated server_scripts fixture. Inspect the actual table after pack edits and archive loading.
;(function () {
    const Fuels = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumFuel')
    const Types = Java.loadClass('com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes')
    const FluidCap = Java.loadClass('com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability')
    const ItemCap = Java.loadClass('com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability')
    const Helper = Java.loadClass('com.gregtechceu.gtceu.api.recipe.RecipeHelper')
    const Registries = Java.loadClass('net.minecraft.core.registries.BuiltInRegistries')
    const List = Java.loadClass('java.util.ArrayList')

    let checked = false
    ServerEvents.tick(event => {
        if (checked) return
        checked = true
        const manager = event.server.getRecipeManager()
        const recipes = new List(manager.getAllRecipesFor(Types.MILLENNIUM_GENERATION))
        const fuels = new List(Fuels.ALL)
        if (fuels.size() !== 28) throw new Error('Expected 28 generators')
        const rods = {
            neutronium_antimatter_fuel_rod: [2, 18, 400],
            draconium_antimatter_fuel_rod: [2, 19, 600],
            cosmicneutronium_antimatter_fuel_rod: [3, 28, 1000],
            infinity_antimatter_fuel_rod: [4, 39, 1600],
            eternity_dark_matter_fuel_rod: [4, 50, 2000],
            strange_annihilation_fuel_rod: [4, 60, 3200]
        }
        let rodCount = 0
        const seen = {}
        function checkGenerator(fuel) {
            const id = fuel.id()
            if (seen[String(id)]) throw new Error('Duplicate generator ' + id)
            seen[String(id)] = true
            const recipe = manager.byKey(id).orElse(null)
            if (!recipe || !recipes.contains(recipe)) throw new Error('Missing ' + id)
            const rod = fuel.rod()
            const inputs = new List(recipe.getInputContents(rod ? ItemCap.CAP : FluidCap.CAP))
            if (recipe.inputs.size() !== 1 || inputs.size() !== 1 || !recipe.outputs.isEmpty() || !recipe.tickInputs.isEmpty())
                throw new Error('Invalid generator I/O ' + id)
            const ingredient = inputs.get(0).content
            // LongIngredient overrides Ingredient under its production SRG name in this Forge pack.
            const variants = rod ? ingredient.getClass().getMethod('m_43908_').invoke(ingredient) : ingredient.getStacks()
            if (Number(variants.length) !== 1) throw new Error('Expected one exact ingredient ' + id)
            const stack = variants[0]
            const name = String(rod ? Registries.ITEM.getKey(stack.getItem()) : Registries.FLUID.getKey(stack.getFluid()))
            const amount = rod && typeof ingredient.getActualAmount === 'function'
                ? ingredient.getActualAmount() : ingredient.getAmount()
            if (rod) {
                rodCount++
                const specification = rods[String(fuel.job())]
                if (!specification || Number(fuel.tier()) !== specification[0] ||
                    Number(fuel.exponent()) !== specification[1] || Number(recipe.duration) !== specification[2] ||
                    !fuel.wireless() || Number(amount) !== 1 || Number(stack.getCount()) !== 1 ||
                    String(stack.getClass().getMethod('m_41782_').invoke(stack)) !== 'false' || stack.isEmpty())
                    throw new Error('Invalid rod ' + id)
            }
            const power = Number(Helper.getOutputEUt(recipe))
            if (name !== String(fuel.ingredient()) || amount - fuel.amount() !== 0 ||
                recipe.duration - fuel.ticks() !== 0 || power - fuel.power('standard') !== 0)
                throw new Error('Incorrect generation contract ' + id + ' ' + name + ' ' + amount
                    + (rod ? ' item' : ' mB') + ', ' + recipe.duration + ' ticks, ' + power + ' EU/t')
            if (!Fuels.standardRecipe(recipe)) throw new Error('Unrecognized generator ' + id)
            if (fuel.wireless()) {
                let actual = String(recipe.data.getString('gt_shanhai:wireless_eut'))
                // Compare decimal strings without passing the wireless rate through a JS Number.
                if (!recipe.tickOutputs.isEmpty() || actual !== '1' + '0'.repeat(Number(fuel.exponent())))
                    throw new Error('Wrong wireless output ' + id + ' ' + actual)
            }
        }
        for (let i = 0; i < fuels.size(); i++) checkGenerator(fuels.get(i))
        if (rodCount !== 6) throw new Error('Expected 6 rod recipes, found ' + rodCount)
        console.info('[MillenniumGeneration] PASS 28 generators (22 fluids, 6 rods)')
    })
})()
