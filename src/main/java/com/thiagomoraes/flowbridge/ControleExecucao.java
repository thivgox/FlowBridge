package com.thiagomoraes.flowbridge;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public class ControleExecucao implements AutoCloseable {

    private final Path pasta = Path.of("dados", "execucao");

    private final Path sinal = pasta.resolve("parar.sinal");

    private final FileChannel canal;

    public ControleExecucao() throws IOException {

        Files.createDirectories(pasta);

        canal = FileChannel.open(
                pasta.resolve("flowbridge.lock"),
                StandardOpenOption.CREATE,
                StandardOpenOption.WRITE
        );

        try {
            if (canal.tryLock() == null) {
                throw new IOException(
                        "FlowBridge ja esta em execucao"
                );
            }

            Files.deleteIfExists(sinal);

        } catch (IOException | RuntimeException e) {

            try {
                canal.close();
            } catch (IOException falha) {
                e.addSuppressed(falha);
            }

            throw e;
        }
    }

    public void aguardarEncerramento()
            throws InterruptedException, IOException {

        while (!Files.exists(sinal)) {
            Thread.sleep(1000);
        }

        Files.deleteIfExists(sinal);

        System.out.println("Encerramento solicitado");
    }

    @Override
    public void close() throws IOException {
        canal.close();
    }
}