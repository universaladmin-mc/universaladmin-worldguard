package dev.universaladmin.worldguard;

import dev.universaladmin.core.PlayerDirectory;
import dev.universaladmin.core.PlayerNames;
import dev.universaladmin.core.PlayerRef;
import dev.universaladmin.core.ServiceRegistry;
import dev.universaladmin.scheduler.TaskScheduler;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Names for ids and ids for names; both may have to look on the disk or in the database. */
public interface PlayerLookup {

    /** The names of players by their id - the id itself for somebody nobody knows. */
    CompletableFuture<Map<UUID, String>> names(Collection<UUID> ids);

    /** Somebody who is online or was here before. */
    CompletableFuture<Optional<PlayerRef>> find(String name);

    /** Through UniversalAdmin: the server's own memory first, then its player directory. */
    static PlayerLookup of(ServiceRegistry services, TaskScheduler scheduler) {
        return new PlayerLookup() {

            @Override
            public CompletableFuture<Map<UUID, String>> names(Collection<UUID> ids) {
                return scheduler.supplyAsync(() -> {
                    Map<UUID, String> names = new HashMap<>();
                    ids.forEach(id -> names.put(id, name(id)));
                    return names;
                });
            }

            private String name(UUID id) {
                String name = PlayerNames.of(id);
                if (!name.equals(id.toString())) {
                    return name;
                }
                return services.get(PlayerDirectory.class).flatMap(directory -> directory.findById(id).join())
                        .map(PlayerRef::name).orElse(name);
            }

            @Override
            public CompletableFuture<Optional<PlayerRef>> find(String name) {
                return services.get(PlayerDirectory.class).map(directory -> directory.findByName(name))
                        .orElseGet(() -> CompletableFuture.completedFuture(Optional.empty()));
            }
        };
    }
}
