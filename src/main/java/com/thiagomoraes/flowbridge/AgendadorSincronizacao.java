package com.thiagomoraes.flowbridge;

import java.nio.file.Path;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class AgendadorSincronizacao {

    private final ScheduledExecutorService agendador =
            Executors.newSingleThreadScheduledExecutor();


    public void iniciar(
            ServicoSincronizacao servico,
            Path vault
    ) {

        agendador.scheduleWithFixedDelay(() -> {

            try {
                System.out.println("Iniciando sincronizacao");

                servico.sincronizar(vault);

                System.out.println("Sincronizacao concluida");

            } catch (InterruptedException e) {

                Thread.currentThread().interrupt();
                agendador.shutdown();

            } catch (Exception e) {

                System.err.println("Falha na sincronizacao: "
                        + e.getMessage());

                e.printStackTrace();
            }

        }, 0, 15, TimeUnit.MINUTES);
    }

    public void parar() {
        System.out.println("encerrando agendador");
        agendador.shutdown();
        try {
            if(!agendador.awaitTermination(2,TimeUnit.MINUTES)){
                agendador.shutdownNow();
            }
        } catch (InterruptedException e) {
            agendador.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

}