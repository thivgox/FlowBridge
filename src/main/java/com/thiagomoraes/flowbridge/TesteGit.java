package com.thiagomoraes.flowbridge;

import java.nio.file.Path;
import java.io.IOException;

public class TesteGit {

    public static void main(String[] args)
            throws IOException, InterruptedException {

        ConfiguracaoFlowBridge configuracao =
                new ConfiguracaoFlowBridge();

        Path vault = configuracao.localizarVault();

        ServicoGit git = new ServicoGit();
        git.atualizarReferencias(vault);

        String ancestral = git.localizarAncestralComum(vault);

        System.out.println("Ancestral comum: " + ancestral);
        System.out.println(
                git.buscarHorarioCommit(
                        vault,
                        "HEAD",
                        "Livros/La tía Julia y el escribidor.md"
                )
        );
        System.out.println(
                "Merge em andamento: " + git.mergeEmAndamento(vault)
        );


    }
}