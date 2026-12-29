package com.thiagomoraes.flowbridge;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;
import java.util.Map;
import java.util.LinkedHashMap;

public class ResolvedorConflitos {

    private final ServicoGit git;
    private final EstrategiaResolucaoConflitos estrategia;

    public ResolvedorConflitos(
            ServicoGit git,
            EstrategiaResolucaoConflitos estrategia
    ) {
        this.git = git;
        this.estrategia = estrategia;
    }

    public DecisaoConflito analisar(
            Path vault,
            String ancestral,
            String arquivo
    ) throws IOException, InterruptedException {

        Optional<Instant> local = git.buscarHorarioCommit(
                vault, ancestral + "..HEAD", arquivo
        );

        Optional<Instant> remota = git.buscarHorarioCommit(
                vault, ancestral + "..origin/main", arquivo
        );

        return estrategia.decidir(local, remota);
    }

    public void resolverTodos(
            Path vault,
            String ancestral
    ) throws IOException, InterruptedException {

        Map<String, DecisaoConflito> decisoes = new LinkedHashMap<>();

        for (String arquivo : git.listarArquivosConflitantes(vault)) {

            git.validarConflitoAutomatico(vault, arquivo);

            String tipo = git.identificarTipoConflito(vault, arquivo);

            if (!tipo.equals("UU")
                    && !tipo.equals("DU")
                    && !tipo.equals("UD")) {

                throw new IOException(
                        "Conflito nao suportado: " + arquivo
                );
            }

            DecisaoConflito decisao = analisar(vault, ancestral, arquivo);

            if (decisao == DecisaoConflito.MANUAL) {
                throw new IOException(
                        "Resolucao manual necessaria: " + arquivo
                );
            }

            decisoes.put(arquivo, decisao);
        }

        for (String arquivo : decisoes.keySet()) {

            String tipo = git.identificarTipoConflito(vault, arquivo);
            DecisaoConflito decisao = decisoes.get(arquivo);

            if (tipo.equals("UU")) {

                git.resolverConflitoEdicao(vault, arquivo, decisao);

            } else if (tipo.equals("DU") || tipo.equals("UD")) {

                git.resolverConflitoExclusao(vault, arquivo, decisao);

            } else {
                throw new IOException("Conflito inesperado: " + arquivo);
            }

            System.out.println("Resolvido: " + arquivo + " - " + decisao);
        }
    }



}