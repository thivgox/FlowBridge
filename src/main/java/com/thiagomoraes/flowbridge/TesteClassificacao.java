package com.thiagomoraes.flowbridge;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Set;

public class TesteClassificacao {

    public static void main(String[] args) throws Exception {

        BancoDados banco = new BancoDados();
        ClienteClassificador cliente = new ClienteClassificador();

        testarLivro(
                banco,
                cliente,
                "M4NPLW7HJGB5MYKLC5HKW4B4O4OGDWTD",
                "2666",
                "Roberto Bolaño"
        );

        testarLivro(
                banco,
                cliente,
                "B08GB5466M",
                "Livro do desassossego",
                "Fernando Pessoa"
        );
    }

    private static void testarLivro(
            BancoDados banco,
            ClienteClassificador cliente,
            String idLivro,
            String titulo,
            String autor
    ) throws Exception {

        Set<String> excluidos =
                banco.buscarIdsExcluidos(idLivro);

        List<Marcacao> marcacoes =
                banco.buscarMarcacoesSalvas(idLivro)
                        .stream()
                        .filter(m -> !excluidos.contains(m.getIdMarcacao()))
                        .filter(m -> "kindle.highlight".equals(m.getTipo()))
                        .filter(m -> m.getTexto() != null)
                        .filter(m -> m.getTexto().trim().length() >= 80)
                        .limit(2)
                        .toList();

        for (Marcacao marcacao : marcacoes) {

            System.out.println("\nLivro: " + titulo);
            System.out.println("Texto: " + marcacao.getTexto());

            JsonNode resultado = cliente.classificar(
                    marcacao.getTexto(),
                    titulo,
                    autor
            );

            System.out.println(resultado.toPrettyString());
        }
    }
}