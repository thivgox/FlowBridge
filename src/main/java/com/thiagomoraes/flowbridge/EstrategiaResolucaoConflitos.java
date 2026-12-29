package com.thiagomoraes.flowbridge;

import java.time.Instant;
import java.util.Optional;

public interface EstrategiaResolucaoConflitos {

    DecisaoConflito decidir(
            Optional<Instant> local,
            Optional<Instant> remota
    );
}