// Install only in the disposable SHDT-TierRoundTrip fixture with fixtures/stellar_applied_harvest.json.
// Set site Energy to 1000000 EU and EnergyBudget to 1. Use an empty Outputs ledger with Progress and Sequence at 0.
;(function () {
    var MetaMachine = Java.loadClass('com.gregtechceu.gtceu.api.machine.MetaMachine')
    var BlockPos = Java.loadClass('net.minecraft.core.BlockPos')
    var position = new BlockPos(602, 204, 514)
    var commandBase = 'shanhai stellar_evolution 602 204 514 '
    var elapsed = 0
    var phase = 0
    var phaseTime = 0
    var startingBatch
    var startingEnergy
    var cost

    ServerEvents.tick(function (event) {
        if (phase >= 4 || event.server.getPlayerList().getPlayers().isEmpty()) return
        var player = event.server.getPlayerList().getPlayers().get(0)
        var level = player.serverLevel()
        var machine = MetaMachine.getMachine(level, position)
        if (++elapsed < 100) return
        function run(command) {
            return event.server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), commandBase + command)
        }
        function check(condition, detail) {
            if (condition) return
            phase = 5
            throw new Error('[STELLAR-APPLIED] FAIL ' + detail)
        }
        check(elapsed < 480, 'experiment did not settle before timeout in phase ' + phase)
        check(machine != null, 'fixture controller unavailable')
        var summary = machine.stellarEvolutionSummary(level)
        if (phase === 0) {
            check(run('status') === 1, 'owner-authorized site')
            machine.setWorkingEnabled(false)
            cost = Number(summary.getString('energyPerJob'))
            startingBatch = Number(summary.getLong('batch'))
            startingEnergy = Number(summary.getString('energyBuffered'))
            check(cost > 1 && Number.isFinite(cost) && startingEnergy === 1000000 && startingBatch === 0,
                'short fixture recipe and unspent starting EU')
            check(run('hold_output true') === 1 && run('parallel 2') === 1, 'manual full batch')
            check(run('energy_budget ' + cost) === 1, 'set exact one-job budget')
            check(run('experiment start energy') === 1 && run('experiment pause') === 1, 'start and pause')
            machine.setWorkingEnabled(true)
            phase = 1
            phaseTime = elapsed
        } else if (phase === 1 && elapsed - phaseTime >= 24) {
            check(String(summary.getString('limit')) === 'budget', 'budget reported as active constraint')
            check(Number(summary.getLong('batch')) === startingBatch, 'full batch rejected by budget')
            check(Number(summary.getString('energyBuffered')) === startingEnergy, 'blocked batch spent nothing')
            check(run('experiment resume') === 1 && run('automatic') === 1, 'resume sampling in automatic mode')
            phase = 2
        } else if (phase === 2 && Number(summary.getLong('batch')) >= startingBatch + 2) {
            machine.setWorkingEnabled(false)
            check(Number(summary.getLong('parallel')) === 1, 'actual settlement was capped to one job')
            check(Number(summary.getString('energyBuffered')) === startingEnergy - 2 * cost, 'exact energy debit for two jobs')
            check(run('experiment status') === 1, 'completed report accessible to owner')
            console.info('[STELLAR-APPLIED] PASS two settled jobs, exact EU debit and one-job cap, EU per job ' + cost)
            phase = 4
        }
    })
})()
