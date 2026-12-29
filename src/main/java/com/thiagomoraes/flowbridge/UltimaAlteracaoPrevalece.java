package com.thiagomoraes.flowbridge;

import java.time.Instant;
import java.util.Optional;

public class UltimaAlteracaoPrevalece
        implements EstrategiaResolucaoConflitos {

    @Override
    public DecisaoConflito decidir(
            Optional<Instant> local,
            Optional<Instant> remota
    ){
        if(local.isEmpty() || remota.isEmpty()){
            return DecisaoConflito.MANUAL;
        }
        if(local.get().isAfter(remota.get())){
            return DecisaoConflito.LOCAL;
        }
        if(remota.get().isAfter(local.get())){
            return DecisaoConflito.REMOTA;
        }
        return DecisaoConflito.MANUAL;
    }

}
