package com.thiagomoraes.flowbridge;

import java.io.IOException;
import java.nio.file.Path;

public class ServicoMerge {

    private final ServicoGit git;
    private final ResolvedorConflitos resolvedor;

    public ServicoMerge(
            ServicoGit git,
            ResolvedorConflitos resolvedor
    ) {
        this.git = git;
        this.resolvedor = resolvedor;
    }

    public void integrar(Path vault)
            throws IOException, InterruptedException {

        if (git.mergeEmAndamento(vault)) {
            throw new IOException("Ja existe um merge em andamento");
        }

        if (git.possuiAlteracoes(vault)) {
            throw new IOException("Existem alteracoes locais pendentes");
        }

        String ancestral = git.localizarAncestralComum(vault);

        try {

            try {
                System.out.println(git.iniciarMerge(vault));

            } catch (IOException e) {

                if (!git.mergeEmAndamento(vault)
                        || git.listarArquivosConflitantes(vault).isEmpty()) {
                    throw e;
                }

                System.out.println("Conflitos detectados");
            }

            if (git.mergeEmAndamento(vault)) {

                resolvedor.resolverTodos(vault, ancestral);

                System.out.println(git.finalizarMerge(vault));
            }

        } catch (IOException | InterruptedException e) {

            try {
                git.cancelarMerge(vault);

            } catch (IOException | InterruptedException falha) {

                e.addSuppressed(falha);

                if (falha instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
            }

            throw e;
        }
    }
}