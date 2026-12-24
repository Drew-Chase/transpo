package com.github.drewchase.fabric.transpo.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.lang.reflect.Constructor;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Turns the packet records into bytes and back, from the types of their components. A record may hold other records,
 * lists and optional values. A type that is missing here fails when its packet is registered, not when it is sent.
 */
final class RecordCodec {
    private static final Map<Type, Codec<?>> SIMPLE = Map.ofEntries(
            entry(boolean.class, FriendlyByteBuf::writeBoolean, FriendlyByteBuf::readBoolean),
            entry(int.class, FriendlyByteBuf::writeVarInt, FriendlyByteBuf::readVarInt),
            entry(Integer.class, FriendlyByteBuf::writeVarInt, FriendlyByteBuf::readVarInt),
            entry(long.class, FriendlyByteBuf::writeVarLong, FriendlyByteBuf::readVarLong),
            entry(Long.class, FriendlyByteBuf::writeVarLong, FriendlyByteBuf::readVarLong),
            entry(float.class, FriendlyByteBuf::writeFloat, FriendlyByteBuf::readFloat),
            entry(Float.class, FriendlyByteBuf::writeFloat, FriendlyByteBuf::readFloat),
            entry(String.class, FriendlyByteBuf::writeUtf, FriendlyByteBuf::readUtf),
            entry(UUID.class, (buf, id) -> buf.writeLong(id.getMostSignificantBits()).writeLong(id.getLeastSignificantBits()), buf -> new UUID(buf.readLong(), buf.readLong())),
            entry(BlockPos.class, (buf, pos) -> buf.writeLong(pos.asLong()), buf -> BlockPos.of(buf.readLong())),
            entry(ResourceLocation.class, (buf, id) -> buf.writeUtf(id.toString()), buf -> {
                ResourceLocation id = ResourceLocation.tryParse(buf.readUtf());
                if (id == null) throw new IllegalArgumentException("Not an ID");
                return id;
            }));

    private RecordCodec() {
    }

    interface Codec<T> {
        void write(FriendlyByteBuf buf, T value);

        T read(FriendlyByteBuf buf);
    }

    @FunctionalInterface
    private interface Writer<T> {
        void write(FriendlyByteBuf buf, T value);
    }

    @FunctionalInterface
    private interface Reader<T> {
        T read(FriendlyByteBuf buf);
    }

    private static <T> Codec<T> codec(Writer<T> writer, Reader<T> reader) {
        return new Codec<>() {
            @Override
            public void write(FriendlyByteBuf buf, T value) {
                writer.write(buf, value);
            }

            @Override
            public T read(FriendlyByteBuf buf) {
                return reader.read(buf);
            }
        };
    }

    private static <T> Map.Entry<Type, Codec<?>> entry(Class<T> type, Writer<T> writer, Reader<T> reader) {
        return Map.entry(type, codec(writer, reader));
    }

    static <R extends Record> Codec<R> of(Class<R> type) {
        RecordComponent[] components = type.getRecordComponents();
        Class<?>[] types = new Class<?>[components.length];
        List<Codec<Object>> codecs = new ArrayList<>();
        for (int i = 0; i < components.length; i++) {
            types[i] = components[i].getType();
            codecs.add(find(components[i].getGenericType()));
        }
        Constructor<R> constructor;
        try {
            constructor = type.getDeclaredConstructor(types);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
        return codec((buf, value) -> {
            try {
                for (int i = 0; i < components.length; i++) codecs.get(i).write(buf, components[i].getAccessor().invoke(value));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Cannot write " + type.getSimpleName(), e);
            }
        }, buf -> {
            Object[] values = new Object[components.length];
            for (int i = 0; i < values.length; i++) values[i] = codecs.get(i).read(buf);
            try {
                return constructor.newInstance(values);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Cannot read " + type.getSimpleName(), e);
            }
        });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Codec<Object> find(Type type) {
        if (type instanceof ParameterizedType generic) {
            Codec<Object> inner = find(generic.getActualTypeArguments()[0]);
            if (generic.getRawType() == List.class) return (Codec) list(inner);
            if (generic.getRawType() == Optional.class) return (Codec) optional(inner);
        } else if (type instanceof Class<?> known) {
            if (known.isRecord()) return (Codec) of((Class<Record>) known);
            if (known.isEnum()) return (Codec) constant(known.getEnumConstants());
            Codec<?> simple = SIMPLE.get(known);
            if (simple != null) return (Codec<Object>) simple;
        }
        throw new IllegalArgumentException("Packets cannot hold " + type.getTypeName());
    }

    private static Codec<List<Object>> list(Codec<Object> inner) {
        return codec((buf, values) -> {
            buf.writeVarInt(values.size());
            for (Object value : values) inner.write(buf, value);
        }, buf -> {
            // The size comes from the other side, so it is not used to reserve memory.
            int size = buf.readVarInt();
            if (size < 0 || size > buf.readableBytes()) throw new IllegalArgumentException("List too long");
            List<Object> values = new ArrayList<>();
            for (int i = 0; i < size; i++) values.add(inner.read(buf));
            return values;
        });
    }

    private static Codec<Optional<Object>> optional(Codec<Object> inner) {
        return codec((buf, value) -> {
            buf.writeBoolean(value.isPresent());
            value.ifPresent(present -> inner.write(buf, present));
        }, buf -> buf.readBoolean() ? Optional.of(inner.read(buf)) : Optional.empty());
    }

    private static Codec<Object> constant(Object[] constants) {
        return codec((buf, value) -> buf.writeVarInt(((Enum<?>) value).ordinal()), buf -> {
            int ordinal = buf.readVarInt();
            if (ordinal < 0 || ordinal >= constants.length) throw new IllegalArgumentException("Unknown value");
            return constants[ordinal];
        });
    }
}
