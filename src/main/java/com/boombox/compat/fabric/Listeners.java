package com.boombox.compat.fabric;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Lista simples de ouvintes, no lugar do Event da Fabric API. */
public final class Listeners<T> {
    private final List<T> list = new CopyOnWriteArrayList<>();

    public void register(T listener) {
        list.add(listener);
    }

    public void forEach(Consumer<T> call) {
        list.forEach(call);
    }
}
