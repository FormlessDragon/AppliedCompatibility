package appeng.fluids.util;

import appeng.api.storage.data.IAEStack;

import java.util.Iterator;
import java.util.NoSuchElementException;

public class MeaningfulFluidIterator<T extends IAEStack<?>> implements Iterator<T> {

    private final Iterator<T> parent;
    private T next;

    public MeaningfulFluidIterator(final Iterator<T> parent) {
        this.parent = parent;
        advance();
    }

    @Override
    public boolean hasNext() {
        return this.next != null;
    }

    @Override
    public T next() {
        if (this.next == null) {
            throw new NoSuchElementException();
        }
        final T result = this.next;
        advance();
        return result;
    }

    private void advance() {
        this.next = null;
        while (this.parent.hasNext()) {
            final T candidate = this.parent.next();
            if (candidate != null && candidate.isMeaningful()) {
                this.next = candidate;
                return;
            }
        }
    }
}
