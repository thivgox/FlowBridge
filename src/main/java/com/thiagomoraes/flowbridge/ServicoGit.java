package com.thiagomoraes.flowbridge;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.TimeUnit;
import java.time.Instant;
import java.util.Optional;
import java.util.Locale;

public class ServicoGit {
    private String executarGit(
            Path vault,
            String... argumentos
    ) throws IOException, InterruptedException {

        List<String> comando = new ArrayList<>();

        comando.add("git");
        comando.addAll(List.of(argumentos));

        ProcessBuilder pb = new ProcessBuilder(comando);

        pb.directory(vault.toFile());
        pb.redirectErrorStream(true);

        pb.environment().put("GIT_TERMINAL_PROMPT", "0");

        Path log = Files.createTempFile("flowbridge-git-", ".log");

        try {

            pb.redirectOutput(log.toFile());

            Process process = pb.start();

            try {

                if (!process.waitFor(60, TimeUnit.SECONDS)) {
                    throw new IOException(
                            "Tempo limite de execucao do Git atingido"
                    );
                }

                String saida = Files.readString(
                        log, StandardCharsets.UTF_8
                );

                if (process.exitValue() != 0) {
                    throw new IOException("Erro no Git: " + saida);
                }

                return saida;

            } finally {

                if (process.isAlive()) {
                    process.descendants().forEach(
                            ProcessHandle::destroyForcibly
                    );

                    process.destroyForcibly();
                }
            }

        } finally {

            try {
                Files.deleteIfExists(log);
            } catch (IOException e) {
                System.err.println("Nao foi possivel apagar o log temporario");
            }
        }
    }

    public String verificarStatus(Path vault)
            throws IOException, InterruptedException {

        return executarGit(vault, "status", "--short");
    }

    public boolean possuiAlteracoes(Path vault)
            throws IOException, InterruptedException {

        String resultado = executarGit(
                vault, "status", "--porcelain"
        );

        return !resultado.isBlank();
    }

    public void adicionarArquivos(Path vault)
            throws IOException, InterruptedException {

        executarGit(vault, "add", "-A", "--", "*.md");
    }

    public String verificarStaging(Path vault)
            throws IOException, InterruptedException {

        return executarGit(
                vault, "-c", "core.quotepath=false",
                "diff", "--cached", "--name-status"
        );
    }

    public String criarCommit(
            Path vault,
            String mensagem
    ) throws IOException, InterruptedException {

        if (verificarStaging(vault).isBlank()) {
            return "Nenhum arquivo preparado para commit";
        }

        return executarGit(
                vault, "commit", "-m", mensagem
        );
    }

    public String baixarAlteracoes(Path vault)
            throws IOException, InterruptedException {

        return executarGit(
                vault, "pull", "--ff-only"
        );
    }

    public String enviarAlteracoes(Path vault)
            throws IOException, InterruptedException {

        return executarGit(
                vault, "push", "origin", "main"
        );
    }

    public void registrarAlteracoes(Path vault)
            throws IOException, InterruptedException {

        if (!verificarStaging(vault).isBlank()) {
            throw new IOException(
                    "Existem arquivos previamente preparados no Git"
            );
        }

        if (!possuiAlteracoes(vault)) {
            System.out.println("Nenhuma alteracao local");
            return;
        }

        adicionarArquivos(vault);

        System.out.println(
                criarCommit(vault, "FlowBridge: sincronizacao")
        );
    }

    public Optional<Instant> buscarHorarioCommit(
            Path vault,
            String referencia,
            String arquivo
    ) throws IOException, InterruptedException {
        String resultado = executarGit(
                vault,
                "--literal-pathspecs",
                "log",
                "-1",
                "--format=%ct",
                referencia,
                "--",
                arquivo
        );
        if (resultado.isBlank()) {
            return Optional.empty();
        }
        long timestamp = Long.parseLong(resultado.strip());
        return Optional.of(Instant.ofEpochSecond(timestamp));
    }

    public String atualizarReferencias(Path vault)
            throws IOException, InterruptedException {

        return executarGit(vault, "fetch", "origin");
    }

    public String localizarAncestralComum(Path vault)
            throws IOException, InterruptedException {

        return executarGit(
                vault,
                "merge-base",
                "HEAD",
                "origin/main"
        ).strip();
    }

    public List<String> listarArquivosConflitantes(Path vault)
            throws IOException, InterruptedException {

        String resultado = executarGit(
                vault,
                "diff",
                "--name-only",
                "--diff-filter=U",
                "-z"
        );

        if (resultado.isEmpty()) {
            return List.of();
        }

        return List.of(resultado.split("\0"));
    }

    public String identificarTipoConflito(
            Path vault,
            String arquivo
    ) throws IOException, InterruptedException {

        String resultado = executarGit(
                vault,
                "--literal-pathspecs",
                "status",
                "--porcelain=v1",
                "--",
                arquivo
        );

        if (resultado.length() < 2) {
            throw new IOException("Conflito nao encontrado: " + arquivo);
        }

        return resultado.substring(0, 2);
    }

    public void resolverConflitoExclusao(
            Path vault,
            String arquivo,
            DecisaoConflito decisao
    ) throws IOException, InterruptedException {
        validarConflitoAutomatico(vault, arquivo);

        String tipo = identificarTipoConflito(vault, arquivo);

        if (!tipo.equals("DU") && !tipo.equals("UD")) {
            throw new IOException("Tipo de conflito incompatível");
        }

        if (decisao == DecisaoConflito.MANUAL) {
            throw new IOException("Necessaria resolucao manual");
        }

        boolean excluir =
                (tipo.equals("DU") && decisao == DecisaoConflito.LOCAL)
                        || (tipo.equals("UD") && decisao == DecisaoConflito.REMOTA);

        if (excluir) {

            executarGit(vault, "--literal-pathspecs", "rm", "--", arquivo);

        } else {

            String versao = decisao == DecisaoConflito.LOCAL
                    ? "--ours"
                    : "--theirs";

            executarGit(vault, "--literal-pathspecs",
                    "checkout", versao, "--", arquivo);

            executarGit(vault, "--literal-pathspecs", "add", "--", arquivo);
        }
    }

    public void resolverConflitoEdicao(
            Path vault,
            String arquivo,
            DecisaoConflito decisao
    ) throws IOException, InterruptedException {

        validarConflitoAutomatico(vault, arquivo);

        if (!identificarTipoConflito(vault, arquivo).equals("UU")
                || decisao == DecisaoConflito.MANUAL) {

            throw new IOException("Conflito exige revisao manual");
        }

        String base = executarGit(
                vault, "rev-parse", "--verify", ":1:" + arquivo
        ).strip();

        String local = executarGit(
                vault, "rev-parse", "--verify", ":2:" + arquivo
        ).strip();

        String remoto = executarGit(
                vault, "rev-parse", "--verify", ":3:" + arquivo
        ).strip();

        String versao = decisao == DecisaoConflito.LOCAL
                ? "--ours"
                : "--theirs";

        String resultado = executarGit(
                vault, "merge-file", "--object-id",
                versao, local, base, remoto
        ).strip();

        executarGit(
                vault, "update-index", "--cacheinfo",
                "100644", resultado, arquivo
        );

        executarGit(
                vault, "--literal-pathspecs",
                "checkout-index", "-f", "--", arquivo
        );
    }

    public String finalizarMerge(Path vault)
            throws IOException, InterruptedException {

        executarGit(vault, "rev-parse", "--verify", "MERGE_HEAD");

        if (!listarArquivosConflitantes(vault).isEmpty()) {
            throw new IOException(
                    "Ainda existem conflitos nao resolvidos"
            );
        }

        return executarGit(
                vault,
                "commit",
                "-m",
                "FlowBridge: resolucao de conflitos"
        );
    }

    public void validarConflitoAutomatico(
            Path vault,
            String arquivo
    ) throws IOException, InterruptedException {

        String caminho = arquivo
                .replace('\\', '/')
                .toLowerCase(Locale.ROOT);

        if (!caminho.endsWith(".md")) {
            throw new IOException(
                    "Formato nao suportado: " + arquivo
            );
        }

        if (caminho.startsWith("livros/")
                || caminho.startsWith("marcacoes/")
                || caminho.startsWith("temas/")) {

            throw new IOException(
                    "Arquivo gerenciado pelo FlowBridge: " + arquivo
            );
        }
        validarVersoesConflitantes(vault, arquivo);
    }

    private void validarVersoesConflitantes(
            Path vault,
            String arquivo
    ) throws IOException, InterruptedException {

        String resultado = executarGit(
                vault,
                "--literal-pathspecs",
                "ls-files",
                "--unmerged",
                "--",
                arquivo
        );

        if (resultado.isBlank()) {
            throw new IOException("Versoes conflitantes nao encontradas");
        }

        for (String linha : resultado.lines().toList()) {

            String[] campos = linha.split("\t", 2);
            String[] dados = campos[0].split(" ");

            if (campos.length != 2 || dados.length != 3
                    || !dados[0].equals("100644")) {

                throw new IOException(
                        "Tipo de arquivo nao suportado: " + arquivo
                );
            }

            String conteudo = executarGit(
                    vault, "cat-file", "blob", dados[1]
            );

            if (conteudo.contains("<!-- flowbridge-")) {

                throw new IOException(
                        "Nota gerenciada pelo FlowBridge: " + arquivo
                );
            }

        }
    }

    public boolean mergeEmAndamento(Path vault)
            throws IOException, InterruptedException {

        String caminho = executarGit(
                vault, "rev-parse",
                "--path-format=absolute",
                "--git-path", "MERGE_HEAD"
        ).strip();

        return Files.exists(Path.of(caminho));
    }

    public String iniciarMerge(Path vault)
            throws IOException, InterruptedException {

        if (mergeEmAndamento(vault)) {
            throw new IOException("Ja existe um merge em andamento");
        }

        if (possuiAlteracoes(vault)) {
            throw new IOException("Existem alteracoes locais pendentes");
        }

        return executarGit(
                vault, "merge", "--ff", "--no-commit",
                "--no-edit", "origin/main"
        );
    }

    public void cancelarMerge(Path vault)
            throws IOException, InterruptedException {

        if (mergeEmAndamento(vault)) {
            executarGit(vault, "merge", "--abort");
        }
    }

    public void validarRepositorio(Path vault)
            throws IOException, InterruptedException {

        String raiz = executarGit(
                vault, "rev-parse", "--show-toplevel"
        ).strip();

        if (!Files.isSameFile(vault, Path.of(raiz))) {
            throw new IOException("Repositorio Git incorreto");
        }

        String branch = executarGit(
                vault, "branch", "--show-current"
        ).strip();

        if (!branch.equals("main")) {
            throw new IOException("Branch inesperada: " + branch);
        }

        for (String operacao : List.of(
                "MERGE_HEAD", "CHERRY_PICK_HEAD", "REVERT_HEAD",
                "rebase-merge", "rebase-apply", "sequencer"
        )) {

            if (Files.exists(vault.resolve(".git").resolve(operacao))) {
                throw new IOException("Operacao Git pendente: " + operacao);
            }
        }
    }

}
