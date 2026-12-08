package com.dishanhai.gt_shanhai.client.renderer.chaos;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/** Rapid preview changes retain at most the running CPU bake and the latest waiting one. */
final class TerminalSceneQueue {
    private final Executor executor;
    private Work<?> waiting;
    private boolean busy;
    private record Work<T>(Supplier<T> supplier,CompletableFuture<T> result) {
        void run(){if(!result.isCancelled()){try{result.complete(supplier.get());}catch(RuntimeException e){result.completeExceptionally(e);}}}
    }
    TerminalSceneQueue(Executor executor){this.executor=executor;}
    synchronized <T> CompletableFuture<T> submit(Supplier<T> supplier){
        if(waiting!=null)waiting.result().cancel(false);
        var work=new Work<>(supplier,new CompletableFuture<T>());waiting=work;
        if(!busy){busy=true;executor.execute(this::drain);}
        return work.result();
    }
    private void drain(){for(;;){
        Work<?> work;synchronized(this){work=waiting;waiting=null;if(work==null){busy=false;return;}}
        work.run();
    }}
}
