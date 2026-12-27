package com.thiagomoraes.flowbridge;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.FileAlreadyExistsException;
import java.sql.SQLException;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public class LaboratorioObsidian {

    public static void main(String[] args)
            throws IOException, SQLException {

        if (!Files.isRegularFile(
                Path.of("dados", "flowbridge.db"))) {

            throw new IOException("Banco FlowBridge nao encontrado");
        }

        BancoDados banco = new BancoDados();

        Path vault = Path.of(
                "dados", "laboratorio-obsidian"
        );

        StringBuilder semClassificacao =
                new StringBuilder(
                        "## Destaques sem classificacao\n\n"
                );

        exportarAmostra(
                banco,
                vault,
                "M4NPLW7HJGB5MYKLC5HKW4B4O4OGDWTD",
                "2666",
                semClassificacao
        );

        exportarAmostra(
                banco,
                vault,
                "B08GB5466M",
                "Livro do desassossego",
                semClassificacao
        );

        gravarSeNovo(
                vault.resolve("Temas/Sem classificacao.md"),
                semClassificacao.toString()
        );

        System.out.println(
                "Vault de teste: " + vault.toAbsolutePath()
        );
    }

    private static void exportarAmostra(
            BancoDados banco,
            Path vault,
            String idLivro,
            String titulo,
            StringBuilder semClassificacao
    ) throws IOException, SQLException {

        List<Marcacao> marcacoes =
                banco.buscarMarcacoesSalvas(idLivro)
                        .stream()
                        .filter(m ->
                                "kindle.highlight".equals(m.getTipo())
                                        && m.getTexto() != null
                                        && !m.getTexto().isBlank()
                        )
                        .sorted(
                                Comparator.comparing(
                                        Marcacao::getPosicaoInicial,
                                        Comparator.nullsLast(
                                                Comparator.naturalOrder()
                                        )
                                )
                        )
                        .limit(3)
                        .toList();

        StringBuilder visaoLivro =
                new StringBuilder("## Destaques\n\n");

        semClassificacao.append("## [[Livros/")
                .append(titulo)
                .append("]]\n\n");

        for (Marcacao marcacao : marcacoes) {

            String chave = idLivro + ":"
                    + marcacao.getIdMarcacao();

            String id = UUID.nameUUIDFromBytes(
                            chave.getBytes(StandardCharsets.UTF_8)
                    )
                    .toString()
                    .replace("-", "")
                    .substring(0, 16);

            String destino = "Marcacoes/Destaque-" + id;

            String texto = marcacao.getTexto()
                    .replace("\r\n", "\n")
                    .replace("\r", "\n")
                    .replace("\n", "\n> ");

            String nota =
                    "**Livro:** [[Livros/" + titulo + "]]\n\n"
                            + "**Tema:** [[Temas/Sem classificacao]]\n\n"
                            + "> " + texto + "\n\n^trecho\n\n"
                            + "## Minhas reflexoes\n";

            gravarSeNovo(
                    vault.resolve(destino + ".md"),
                    nota
            );

            String embed =
                    "![[" + destino + "#^trecho]]\n\n";

            visaoLivro.append(embed);
            semClassificacao.append(embed);
        }

        gravarSeNovo(
                vault.resolve("Livros/" + titulo + ".md"),
                visaoLivro.toString()
        );
    }

    private static void gravarSeNovo(
            Path arquivo, String conteudo
    ) throws IOException {

        Files.createDirectories(arquivo.getParent());

        try {

            Files.writeString(
                    arquivo,
                    conteudo,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE_NEW
            );

        } catch (FileAlreadyExistsException e) {

            System.out.println(
                    "Arquivo de teste existente: "
                            + arquivo.getFileName()
            );
        }
    }
}