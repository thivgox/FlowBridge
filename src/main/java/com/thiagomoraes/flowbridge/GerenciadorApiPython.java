package com.thiagomoraes.flowbridge;

import java.io.IOException;
import java.net.ConnectException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

public class GerenciadorApiPython {

    private Process processo;

    private final ClienteExtrator extrator =
            new ClienteExtrator();

    private boolean estaDisponivel()
            throws IOException, InterruptedException {

        try {
            var resposta = extrator.verificarStatus();

            if (resposta.statusCode() != 200) {
                throw new IOException("API respondeu com erro");
            }

            return true;

        } catch (ConnectException e) {
            return false;
        }
    }

    private void iniciar() throws IOException {

        Path projeto = Path.of("")
                .toAbsolutePath()
                .normalize();

        Path python = projeto.resolve(
                ".venv/Scripts/python.exe"
        );

        if (!Files.isRegularFile(python)) {
            throw new IOException(
                    "Interpretador Python nao encontrado: " + python
            );
        }

        ProcessBuilder builder = new ProcessBuilder(
                python.toString(),
                "-m",
                "uvicorn",
                "main:app",
                "--app-dir",
                "api",
                "--host",
                "127.0.0.1",
                "--port",
                "8000"
        );

        builder.directory(projeto.toFile());
        builder.redirectErrorStream(true);
        builder.redirectOutput(ProcessBuilder.Redirect.INHERIT);

        processo = builder.start();
    }

    public synchronized void garantirDisponibilidade()
            throws IOException, InterruptedException {

        if (estaDisponivel()) {
            System.out.println("API ja esta disponivel");
            return;
        }

        if (processo == null || !processo.isAlive()) {
            iniciar();
        }

        long limite = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(30);

        try {
            while (System.nanoTime() < limite) {

                if (!processo.isAlive()) {
                    throw new IOException(
                            "Processo Python encerrado: "
                                    + processo.exitValue()
                    );
                }

                if (estaDisponivel()) {
                    System.out.println("API Python iniciada");
                    return;
                }

                Thread.sleep(500);
            }

            throw new IOException(
                    "Tempo limite de inicializacao da API excedido"
            );

        } catch (IOException | InterruptedException e) {
            parar();
            throw e;
        }
    }

    public synchronized  void parar() {

        if (processo == null) {
            return;
        }

        var filhos = processo.descendants().toList();

        try {
            filhos.forEach(ProcessHandle::destroy);

            processo.destroy();

            processo.waitFor(5, TimeUnit.SECONDS);

        } catch (InterruptedException e) {

            Thread.currentThread().interrupt();

        } finally {

            filhos.stream()
                    .filter(ProcessHandle::isAlive)
                    .forEach(ProcessHandle::destroyForcibly);

            if (processo.isAlive()) {
                processo.destroyForcibly();
            }

            processo = null;
        }
    }
}