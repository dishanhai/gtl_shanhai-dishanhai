import com.dylibso.chicory.build.time.compiler.Config;
import com.dylibso.chicory.build.time.compiler.Generator;
import com.dylibso.chicory.compiler.InterpreterFallback;

import java.nio.file.Path;

final class CompileStarLifterWasm {
    public static void main(String[] args) throws Exception {
        var resources = Path.of(args[1]);
        var generator = new Generator(Config.builder()
                .withWasmFile(Path.of(args[0]))
                .withName("com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterModule")
                .withTargetClassFolder(resources)
                .withTargetWasmFolder(resources)
                .withTargetSourceFolder(Path.of(args[2]))
                .withInterpreterFallback(InterpreterFallback.FAIL)
                .build());
        generator.generateSources();
        generator.generateMetaWasm(generator.generateResources());
    }
}
