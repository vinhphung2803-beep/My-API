package attendqr_api.service;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.function.Function;

/**
 * Repository giả lập trong bộ nhớ bằng java.lang.reflect.Proxy: chạy được cho MỌI interface repository mà không cần Spring.
 * save/findById/findAll/... có sẵn; các truy vấn dẫn xuất (findByXxx) do từng test khai báo qua `query(...)`.
 * Đây là kho dữ liệu giả, còn LOGIC dưới test (LeaveService, PayrollService...) là code thật.
 */
final class Fakes {
    private Fakes() { }

    static final class Repo<T> {
        final List<T> rows = new ArrayList<>();
        final Map<String, Function<Object[], Object>> queries = new HashMap<>();
        int nextId = 1;
        Repo<T> query(String method, Function<Object[], Object> impl) { queries.put(method, impl); return this; }
    }

    @SuppressWarnings("unchecked")
    static <R, T> R proxy(Class<R> iface, Repo<T> repo) {
        InvocationHandler h = (p, m, a) -> {
            Object[] args = a == null ? new Object[0] : a;
            Function<Object[], Object> q = repo.queries.get(m.getName());
            if (q != null) return q.apply(args);
            switch (m.getName()) {
                case "save", "saveAndFlush": return save(repo, args[0]);
                case "saveAll": { List<Object> out = new ArrayList<>(); for (Object o : (Iterable<Object>) args[0]) out.add(save(repo, o)); return out; }
                case "findById": return repo.rows.stream().filter(r -> Objects.equals(idOf(r), args[0])).findFirst();
                case "existsById": return repo.rows.stream().anyMatch(r -> Objects.equals(idOf(r), args[0]));
                case "findAll": return new ArrayList<>(repo.rows);
                case "findAllById": { Set<Object> ids = new HashSet<>(); for (Object i : (Iterable<Object>) args[0]) ids.add(i); return repo.rows.stream().filter(r -> ids.contains(idOf(r))).toList(); }
                case "count": return (long) repo.rows.size();
                case "delete": repo.rows.remove(args[0]); return null;
                case "deleteAll": { if (args.length == 0) repo.rows.clear(); else for (Object o : (Iterable<Object>) args[0]) repo.rows.remove(o); return null; }
                case "flush": return null;
                case "toString": return iface.getSimpleName() + "(fake)";
                case "hashCode": return System.identityHashCode(p);
                case "equals": return p == args[0];
                default: throw new UnsupportedOperationException("Chưa khai báo truy vấn giả cho " + iface.getSimpleName() + "." + m.getName());
            }
        };
        return (R) Proxy.newProxyInstance(iface.getClassLoader(), new Class<?>[]{iface}, h);
    }

    private static <T> Object save(Repo<T> repo, Object e) {
        if (idOf(e) == null) setId(e, repo.nextId++);
        repo.rows.removeIf(r -> Objects.equals(idOf(r), idOf(e)));
        repo.rows.add((T) e);
        return e;
    }
    static Object idOf(Object e) { try { Field f = e.getClass().getDeclaredField("id"); f.setAccessible(true); return f.get(e); } catch (ReflectiveOperationException x) { throw new IllegalStateException(x); } }
    static void setId(Object e, Object id) { try { Field f = e.getClass().getDeclaredField("id"); f.setAccessible(true); f.set(e, id); } catch (ReflectiveOperationException x) { throw new IllegalStateException(x); } }
}
