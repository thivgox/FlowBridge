package com.thiagomoraes.flowbridge;

import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MigradorExportacoes {

    public int migrar(Path vault, BancoDados banco)
            throws IOException, SQLException {

        Path pastaLivros = vault.resolve("Livros");

        int quantidade = 0;

        Pattern padraoLivro = Pattern.compile(
                "(?m)^<!-- flowbridge-asin: (.+?) -->"
        );

        Pattern padraoMarcacao = Pattern.compile(
                "(?m)^<!-- flowbridge-marcacao: (.+?) -->"
        );

        try (var arquivos = Files.list(pastaLivros)) {

            List<Path> notas = arquivos
                    .filter(Files::isRegularFile)
                    .filter(a -> a.toString().endsWith(".md"))
                    .toList();

            for (Path nota : notas) {

                String conteudo = Files.readString(nota);

                Matcher livro = padraoLivro.matcher(conteudo);

                if (!livro.find()) {
                    continue;
                }

                String idLivro = livro.group(1);

                int inicio = conteudo.indexOf("<!-- flowbridge-inicio -->");
                int fim = conteudo.indexOf("<!-- flowbridge-fim -->");

                if (inicio < 0 || fim <= inicio) {
                    throw new IOException("Estrutura inválida: " + nota);
                }

                Matcher marcacoes = padraoMarcacao.matcher(
                        conteudo.substring(inicio, fim)
                );

                List<String> ids = new ArrayList<>();

                while (marcacoes.find()) {
                    ids.add(marcacoes.group(1));
                }

                quantidade += banco.registrarExportacoes(idLivro, ids);
            }
        }

        return quantidade;
    }
}