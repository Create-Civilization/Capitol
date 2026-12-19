package com.createcivilization.capitol.client.gui.manager;

import java.util.function.Supplier;

// One computed value remembered until the things it was computed from change. The Manager asks for its filtered
// and sorted lists several times a frame; this keeps that to a single pass until a snapshot or a filter moves.
// Snapshots are compared by identity (the caches replace them whole), strings and numbers by value.
final class Cached<T> {

	private Object[] keys;
	private T value;

	T get(Supplier<T> make, Object... now) {
		if (keys == null || !same(keys, now)) {
			value = make.get();
			keys = now;
		}
		return value;
	}

	private static boolean same(Object[] a, Object[] b) {
		for (int i = 0; i < a.length; i++) {
			boolean byValue = a[i] instanceof String || a[i] instanceof Number;
			if (a[i] != b[i] && !(byValue && a[i].equals(b[i]))) return false;
		}
		return true;
	}
}
