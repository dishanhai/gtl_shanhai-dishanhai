// Run in a disposable Forge client with the released GTSH and SH-Better-UI JARs and a local test world.
var UrteMinecraft = Java.loadClass("net.minecraft.client.Minecraft")
var UrteCommands = Java.loadClass("net.minecraftforge.client.ClientCommandHandler")
var UrteScreenshot = Java.loadClass("net.minecraft.client.Screenshot")
var urteStep = 0, urteNext = 0, urteDeadline = 0

function urteCheck(value, message) {
    if (!value) throw new Error(message)
    console.info("[URTE-QA] PASS " + message)
}

function urteScreenshot(client, name) {
    UrteScreenshot.grab(client.gameDirectory, "urte-" + name + ".png", client.getMainRenderTarget(),
        result => console.info("[URTE-QA] SCREEN " + name))
}

function urteFindLabel(screen, pattern) {
    for (var widget of screen.children()) {
        if (!String(widget.getClass().getName()).endsWith("ArchivePane")) continue
        var left = widget.getX(), top = widget.getY()
        for (var y = top; y < top + widget.getHeight(); y += 3) {
            for (var x = left; x < left + widget.getWidth(); x += 3) {
                var label = widget.hoverLabel(x, y)
                if (label != null && pattern.test(String(label.getString()))) return [widget, x, y]
            }
        }
    }
    return null
}

ClientEvents.tick(() => {
    var client = UrteMinecraft.getInstance()
    if (!client.level || !client.player || urteStep >= 5) return
    var now = Date.now()
    if (!urteNext) {
        urteNext = now + 7000
        urteDeadline = now + 45000
    }
    if (now < urteNext) return
    try {
        if (now > urteDeadline) throw new Error("timed out")
        var screen = client.screen
        if (urteStep === 0) {
            client.getWindow().setWindowed(1280, 840)
            client.resizeDisplay()
            urteCheck(UrteCommands.runCommand("ukn gt_shanhai:star_lifter#structure"), "open the dossier at a real section")
        } else if (urteStep === 1) {
            urteCheck(screen && String(screen.getClass().getName()).endsWith("StellarEngineeringArchive"), "archive opened")
            screen.keyPressed(69, 0, 0)
            var hit = urteFindLabel(screen, /互动工程模型|可交互工程模型|互動工程模型|interactive structure viewer/)
            urteCheck(hit != null, "typed model link can be hit inside its laid-out span")
            urteCheck(hit[0].hoverLabel(hit[0].getX() + hit[0].getWidth() - 7, hit[2]) == null,
                "trailing paragraph whitespace is outside the link")
            urteScreenshot(client, "wide-structure")
            screen.mouseClicked(hit[1], hit[2], 0)
            screen.mouseReleased(hit[1], hit[2], 0)
        } else if (urteStep === 2) {
            urteScreenshot(client, "opened-model")
            screen.onClose()
            client.getWindow().setWindowed(720, 520)
            client.resizeDisplay()
            urteCheck(UrteCommands.runCommand("ukn gt_shanhai:star_lifter#telemetry"), "telemetry deep link at narrow width")
        } else if (urteStep === 3) {
            urteCheck(screen && screen.width < 455, "compact archive uses the same rich text path")
            screen.keyPressed(69, 0, 0)
            urteScreenshot(client, "compact-telemetry")
            client.getWindow().setGuiScale(1.0)
            screen.resize(client, client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight())
        } else {
            urteCheck(screen && screen.width >= 455, "resizing at GUI Scale 1 reflows the archive")
            urteScreenshot(client, "scale-one")
            console.info("[URTE-QA] COMPLETE")
            client.stop()
        }
        urteStep++
        urteNext = now + 1200
    } catch (error) {
        console.error("[URTE-QA] FAIL step=" + urteStep + " " + error)
        urteScreenshot(client, "failure")
        urteStep = 99
        client.stop()
    }
})
