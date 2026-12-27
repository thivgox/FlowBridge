package com.thiagomoraes.flowbridge;

import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.nio.file.StandardCopyOption;
import java.nio.file.FileAlreadyExistsException;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Set;
import java.util.List;
import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.Comparator;

public class ExportadorObsidian {

    public Path exportarLivro(Livro livro, Path vault, BancoDados banco)
            throws IOException, SQLException {

        Path pastaLivros = vault.resolve("Livros");
        Files.createDirectories(pastaLivros);

        NormalizadorMetadados normalizador = new NormalizadorMetadados();

        String tituloLimpo = normalizador.normalizarTitulo(
                livro.getTitulo(),
                livro.getAutor()
        );

        String autorLimpo = normalizador.normalizarAutor(
                livro.getAutor()
        );

        String tituloSeguro = tituloLimpo
                .replaceAll("[\\\\/:*?\"<>|]", "_");
        Path arquivo = localizarNotaExistente(
                pastaLivros,
                livro.getIdLivro()
        );

        if (arquivo == null) {
            arquivo = pastaLivros.resolve(tituloSeguro + ".md");
        }

        StringBuilder conteudo = new StringBuilder();

        conteudo.append("<!-- flowbridge-asin: ")
                .append(livro.getIdLivro())
                .append(" -->\n\n");

        conteudo.append("**Autor:** ")
                .append(autorLimpo)
                .append("\n\n");

        conteudo.append("## Destaques\n\n");

        String inicio = "<!-- flowbridge-inicio -->";
        String fim = "<!-- flowbridge-fim -->";

        String conteudoAtual = Files.exists(arquivo)
                ? Files.readString(arquivo, StandardCharsets.UTF_8)
                : null;

        Set<String> idsExportados =
                banco.buscarIdsExportados(livro.getIdLivro());

        Set<String> idsExcluidos =
                banco.buscarIdsExcluidos(livro.getIdLivro());

        List<String> idsNovos = new ArrayList<>();

        StringBuilder novosDestaques = new StringBuilder();

        if (conteudoAtual == null && !idsExportados.isEmpty()) {
            throw new IOException(
                    "Nota ausente com exportações registradas: " + arquivo
            );
        }

        for (Marcacao marcacao : livro.getMarcacoesOrdenadas()) {

            if ("kindle.highlight".equals(marcacao.getTipo())
                    && marcacao.getTexto() != null
                    && !marcacao.getTexto().isBlank()) {

                String id = marcacao.getIdMarcacao();

                if (id == null || id.isBlank()) {
                    throw new IOException("Marcação sem identificador");
                }

                if (!idsExportados.contains(id)
                        && !idsNovos.contains(id)
                        && !idsExcluidos.contains(id)) {

                    String identificador =
                            "<!-- flowbridge-marcacao: " + id + " -->";

                    String texto = "> " + marcacao.getTexto() + "\n\n";

                    novosDestaques.append(identificador)
                            .append("\n")
                            .append(texto);

                    idsNovos.add(id);
                }
            }
        }

        String novoConteudo = conteudo.toString()
                + inicio + "\n\n"
                + novosDestaques
                + fim + "\n";

        if (conteudoAtual == null) {

            Files.writeString(
                    arquivo,
                    novoConteudo,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE_NEW
            );

        } else {

            String identificadorLivro =
                    "<!-- flowbridge-asin: " + livro.getIdLivro() + " -->";

            int posicaoInicio = conteudoAtual.indexOf(inicio);
            int posicaoFim = conteudoAtual.indexOf(fim);

            if (!conteudoAtual.startsWith(identificadorLivro)
                    || posicaoInicio < 0
                    || posicaoFim <= posicaoInicio) {

                throw new FileAlreadyExistsException(
                        arquivo.toString()
                );
            }

            if (!novosDestaques.isEmpty()) {

                String atualizado =
                        conteudoAtual.substring(0, posicaoFim)
                                + novosDestaques
                                + conteudoAtual.substring(posicaoFim);

                atualizarArquivo(arquivo, atualizado);
            }
        }

        if (!idsNovos.isEmpty()) {
            banco.registrarExportacoes(
                    livro.getIdLivro(),
                    idsNovos
            );
        }

        limparIdentificadores(arquivo, livro.getIdLivro(), banco);
        reordenarDestaques(arquivo, livro.getIdLivro(), banco);

        return arquivo;
     }

    private void atualizarArquivo(Path arquivo, String conteudo)
            throws IOException {

        Path temporario = Files.createTempFile(
                arquivo.getParent(),
                "flowbridge-",
                ".tmp"
        );

        try {

            Files.writeString(
                    temporario,
                    conteudo,
                    StandardCharsets.UTF_8
            );

            Files.move(
                    temporario,
                    arquivo,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
            );

        } finally {
            Files.deleteIfExists(temporario);
        }
    }

    private void limparIdentificadores(
            Path arquivo, String idLivro, BancoDados banco)
            throws IOException, SQLException {

        String conteudo = Files.readString(
                arquivo, StandardCharsets.UTF_8
        );

        Set<String> idsExportados =
                banco.buscarIdsExportados(idLivro);

        String inicio = "<!-- flowbridge-inicio -->";
        String fim = "<!-- flowbridge-fim -->";

        int posicaoInicio = conteudo.indexOf(inicio);
        int posicaoFim = conteudo.indexOf(fim);

        if (posicaoInicio < 0 || posicaoFim <= posicaoInicio) {
            throw new IOException("Estrutura inválida: " + arquivo);
        }

        int inicioDestaques = posicaoInicio + inicio.length();

        String destaques = conteudo.substring(
                inicioDestaques, posicaoFim
        );

        Pattern padrao = Pattern.compile(
                "(?m)^<!-- flowbridge-marcacao: (.+?) -->\\R"
        );

        Matcher matcher = padrao.matcher(destaques);

        while (matcher.find()) {
            String id = matcher.group(1);

            if (!idsExportados.contains(id)) {
                throw new IOException(
                        "Identificador não registrado: " + id
                );
            }
        }

        String destaquesLimpos = matcher.replaceAll("");

        if (!destaques.equals(destaquesLimpos)) {

            String atualizado =
                    conteudo.substring(0, inicioDestaques)
                            + destaquesLimpos
                            + conteudo.substring(posicaoFim);

            atualizarArquivo(arquivo, atualizado);
        }
    }

    private Path localizarNotaExistente(
            Path pastaLivros, String idLivro
    ) throws IOException {

        String identificador =
                "<!-- flowbridge-asin: " + idLivro + " -->";

        Path encontrada = null;

        try (var arquivos = Files.walk(pastaLivros)) {

            for (Path arquivo : arquivos
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName()
                            .toString().endsWith(".md"))
                    .toList()) {

                try (var leitor = Files.newBufferedReader(
                        arquivo, StandardCharsets.UTF_8)) {

                    if (identificador.equals(leitor.readLine())) {

                        if (encontrada != null) {
                            throw new IOException(
                                    "Mais de uma nota para o livro: "
                                            + idLivro
                            );
                        }

                        encontrada = arquivo;
                    }
                }
            }
        }

        return encontrada;
    }

    private void reordenarDestaques(
            Path arquivo, String idLivro, BancoDados banco)
            throws IOException, SQLException {

        Set<String> ids = banco.buscarIdsExportados(idLivro);
        ids.removeAll(banco.buscarIdsExcluidos(idLivro));
        List<Marcacao> exportadas = new ArrayList<>();

        for(Marcacao marcacao : banco.buscarMarcacoesSalvas(idLivro)){
            if(ids.contains(marcacao.getIdMarcacao())) {
                if (!"kindle.highlight".equals(marcacao.getTipo())
                        || marcacao.getPosicaoInicial() == null
                        || marcacao.getTexto() == null
                        || marcacao.getTexto().isBlank()) {

                    return;
                }
                exportadas.add(marcacao);

            }
        }
        if(exportadas.isEmpty()||exportadas.size() != ids.size()){
            return;
        }

        exportadas.sort(
                Comparator.comparing(Marcacao::getPosicaoInicial)
                        .thenComparing(Marcacao::getIdMarcacao)

        );

        String conteudo = Files.readString(
                arquivo, StandardCharsets.UTF_8
        );

        String inicio = "<!-- flowbridge-inicio -->";
        String fim = "<!-- flowbridge-fim -->";

        int posInicio = conteudo.indexOf(inicio);
        int posFim = conteudo.indexOf(fim);

        if(posInicio < 0 || posFim <= posInicio) {
            throw new IOException("Estrutura invalida: " +arquivo);

        }

        posInicio += inicio.length();
        String atual = normalizarQuebras(
                conteudo.substring(posInicio, posFim)
        );

        List<String> blocos = new ArrayList<>();
        StringBuilder ordenado = new StringBuilder("\n\n");

        for (Marcacao marcacao : exportadas) {
            String bloco = "> "
                    + normalizarQuebras(marcacao.getTexto())
                    + "\n\n";

            blocos.add(bloco);
            ordenado.append(bloco);
        }

        if (atual.equals(ordenado.toString())) {
            return;
        }

        if (!correspondeAosDestaques(atual, blocos)) {

            System.out.println(
                    "Ordem preservada por seguranca: "
                            + arquivo.getFileName()
            );

            return;
        }

        String atualizado = conteudo.substring(0, posInicio)
                + ordenado
                + conteudo.substring(posFim);

        atualizarArquivo(arquivo, atualizado);
    }

    private boolean correspondeAosDestaques(
            String atual, List<String> blocos
    ) {

        if (!atual.startsWith("\n\n")) {
            return false;
        }

        String restante = atual.substring(2);

        blocos.sort(
                Comparator.comparingInt(String::length).reversed()
        );

        while (!blocos.isEmpty()) {

            int indice = -1;

            for (int i = 0; i < blocos.size(); i++) {

                if (restante.startsWith(blocos.get(i))) {

                    indice = i;
                    break;
                }
            }

            if (indice == -1) {
                return false;
            }

            restante = restante.substring(
                    blocos.remove(indice).length()
            );
        }

        return restante.isEmpty();
    }

    private String normalizarQuebras(String texto) {

        return texto.replace("\r\n", "\n")
                .replace("\r", "\n");
    }
}

