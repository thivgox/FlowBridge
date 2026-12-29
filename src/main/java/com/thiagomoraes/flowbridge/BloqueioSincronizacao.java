package com.thiagomoraes.flowbridge;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public class BloqueioSincronizacao implements AutoCloseable {

    private final FileChannel canal;

    public BloqueioSincronizacao(Path vault)
            throws IOException {

        Path arquivoBloqueio = vault.resolve(".git")
                .resolve("flowbridge.lock");

        canal = FileChannel.open(
                arquivoBloqueio,
                StandardOpenOption.CREATE,
                StandardOpenOption.WRITE
        );

        try {

            if (canal.tryLock() == null) {
                throw new IOException("Sincronizacao ja em andamento");
            }

        } catch (IOException | RuntimeException e) {

            try {
                canal.close();
            } catch (IOException falha) {
                e.addSuppressed(falha);
            }

            throw e;
        }
    }

    @Override
    public void close() throws IOException {
        canal.close();
    }
}