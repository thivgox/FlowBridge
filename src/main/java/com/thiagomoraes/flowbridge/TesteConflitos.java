package com.thiagomoraes.flowbridge;

import java.nio.file.Path;
import java.io.IOException;

public class TesteConflitos {

    public static void main(String[] args)
            throws IOException, InterruptedException {

        Path vault = Path.of(
                "C:/Users/thimo/AppData/Local/Temp/FlowBridge-Lab-20261228-164621"
        );

        ServicoGit git = new ServicoGit();

        EstrategiaResolucaoConflitos estrategia =
                new UltimaAlteracaoPrevalece();

        ResolvedorConflitos resolvedor =
                new ResolvedorConflitos(git, estrategia);

        ServicoMerge merge = new ServicoMerge(git, resolvedor);

        merge.integrar(vault);
    }
}