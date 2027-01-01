package com.lowdragmc.lowdraglib2.editor.resource;

import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.Icons;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

public class BuiltinResourceProvider<T> extends ResourceProvider<T> {
    public static final ResourceProviderType TYPE = new ResourceProviderType() {
        @Override
        public String getTypeName() {
            return "built-in";
        }

        @Override
        public IGuiTexture getIcon() {
            return Icons.RESOURCE;
        }

        @Override
        public IResourcePath createFullPath(String path) {
            if (!path.contains(":")) {
                path = "built-in:" + path;
            }
            return new BuiltinPath(path);
        }
    };

    @Getter
    public final String name;
    private final Map<IResourcePath, Supplier<? extends T>> makers = new ConcurrentHashMap<>();

    public BuiltinResourceProvider(String name, ResourceInstance<T> resourceInstance) {
        super(resourceInstance);
        this.name = name;
    }

    /** For what takes a while to make: that happens once somebody asks for it. Listing the names does not. */
    public void addLazyResource(String name, Supplier<? extends T> maker) {
        var path = createSubPath(name);
        contents.put(path, null);
        makers.put(path, maker);
    }

    @Override
    public boolean addResource(IResourcePath path, T resource) {
        if (!super.addResource(path, resource)) return false;
        makers.remove(path);
        return true;
    }

    @Override
    public T removeResource(IResourcePath path) {
        if (path != null) makers.remove(path);
        return super.removeResource(path);
    }

    @Override
    public T getResource(IResourcePath path) {
        var maker = path == null ? null : makers.get(path);
        if (maker == null) return super.getResource(path);
        synchronized (maker) {
            if (makers.containsKey(path)) {
                contents.put(path, maker.get());
                makers.remove(path);
            }
        }
        return super.getResource(path);
    }

    @Override
    public @NotNull Iterator<Map.Entry<IResourcePath, T>> iterator() {
        return contents.keySet().stream().<Map.Entry<IResourcePath, T>>map(Entry::new).iterator();
    }

    private class Entry implements Map.Entry<IResourcePath, T> {
        private final IResourcePath path;

        private Entry(IResourcePath path) {
            this.path = path;
        }

        @Override
        public IResourcePath getKey() {
            return path;
        }

        @Override
        public T getValue() {
            return getResource(path);
        }

        @Override
        public T setValue(T value) {
            throw new UnsupportedOperationException();
        }
    }

    @Override
    public boolean supportResourcePath(IResourcePath path) {
        return path instanceof BuiltinPath;
    }

    @Override
    public ResourceProviderType getType() {
        return TYPE;
    }

    @Override
    public IResourcePath createSubPath(String name) {
        return new BuiltinPath("%s:%s".formatted(this.name, name));
    }

    @Override
    public String getResourceName(IResourcePath path) {
        if (path instanceof BuiltinPath builtinPath) {
            if (builtinPath.getPath().startsWith(name + ":")) {
                return builtinPath.getPath().substring(name.length() + 1);
            }
        }
        return super.getResourceName(path);
    }

    @Override
    public boolean canRemove(IResourcePath path) {
        return false;
    }

    @Override
    public boolean canRename(IResourcePath path) {
        return false;
    }

    @Override
    public boolean canEdit(IResourcePath path) {
        return false;
    }

    /**
     * Copying is allowed even though nothing else is: a copy is written into a provider the user
     * chooses, not back into this one, so it is the supported way to fork a builtin resource into
     * something editable.
     *
     * @see com.lowdragmc.lowdraglib2.editor.ui.resource.ResourceProviderContainer#copyResource
     */
    @Override
    public boolean canCopy(IResourcePath path) {
        return true;
    }

    @Override
    public boolean supportAdd() {
        return false;
    }
}
