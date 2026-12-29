package com.thiagomoraes.flowbridge;

import java.io.IOException;
import java.nio.file.Path;

public class Main {

    public static void main(String[] args) throws IOException {

        System.out.println("FlowBridge init");

        ConfiguracaoFlowBridge configuracao =
                new ConfiguracaoFlowBridge();

        Path vault = configuracao.localizarVault();

        ControleExecucao controle =
                new ControleExecucao();

        GerenciadorApiPython api =
                new GerenciadorApiPython();

        ServicoSincronizacao servico =
                new ServicoSincronizacao(api);

        AgendadorSincronizacao agendador =
                new AgendadorSincronizacao();

        Runtime.getRuntime().addShutdownHook(
                new Thread(() -> {
                    try {
                        agendador.parar();
                    } finally {
                        try {
                            api.parar();
                        } finally {
                            try {
                                controle.close();
                            } catch (IOException e) {
                                e.printStackTrace();
                            }
                        }
                    }
                })
        );

        int codigoSaida = 0;

        try {
            agendador.iniciar(servico, vault);

            controle.aguardarEncerramento();

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();

        } catch (IOException | RuntimeException e) {
            e.printStackTrace();
            codigoSaida = 1;
        }

        System.exit(codigoSaida);
    }
}