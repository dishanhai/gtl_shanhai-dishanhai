package com.dishanhai.gt_shanhai.client.renderer.chaos;
import org.junit.jupiter.api.Test;
import java.util.ArrayDeque;
import java.util.ArrayList;
import static org.junit.jupiter.api.Assertions.*;

class OrbitalTerminalPrepareTest {
    @Test void queuedReopenKeepsOnlyLatestAndCancelledViewNeverBakes(){
        var tasks=new ArrayDeque<Runnable>();var queue=new TerminalSceneQueue(tasks::addLast);var calls=new ArrayList<Integer>();
        var one=queue.submit(()->calls.add(1));queue.submit(()->calls.add(2));var last=queue.submit(()->calls.add(3));
        assertTrue(one.isCancelled());assertEquals(1,tasks.size());tasks.removeFirst().run();assertEquals(java.util.List.of(3),calls);assertTrue(last.join());
        var off=queue.submit(()->calls.add(4));off.cancel(false);tasks.removeFirst().run();assertEquals(1,calls.size());
    }
    @Test void oneRunningBakeAndLatestOnly(){
        var tasks=new ArrayDeque<Runnable>();var queue=new TerminalSceneQueue(tasks::addLast);var marks=new ArrayList<Integer>();
        queue.submit(()->{marks.add(1);queue.submit(()->marks.add(2));queue.submit(()->marks.add(3));assertTrue(tasks.isEmpty());return 1;});
        tasks.removeFirst().run();assertEquals(java.util.List.of(1,3),marks);
    }
}
