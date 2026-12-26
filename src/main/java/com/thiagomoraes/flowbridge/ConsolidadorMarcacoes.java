package com.thiagomoraes.flowbridge;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ConsolidadorMarcacoes {

    private String gerarChave(Marcacao marcacao) {

        Long fim = "kindle.bookmark".equals(marcacao.getTipo())
                ? null
                : marcacao.getPosicaoFinal();

        return marcacao.getTipo()
                + ":" + marcacao.getPosicaoInicial()
                + ":" + fim;
    }

    public int consolidar(
            Livro livro,
            List<Marcacao> marcacoesSqlite,
            List<Marcacao> marcacoesSalvas) {

        Map<String, Marcacao> salvasPorPosicao = new HashMap<>();

        for (Marcacao marcacao : marcacoesSalvas) {
            salvasPorPosicao.put(gerarChave(marcacao), marcacao);
        }

        Map<String, Marcacao> marcacoesPorPosicao = new HashMap<>();

        for (Marcacao marcacao : livro.getMarcacoes()) {

            String chave = gerarChave(marcacao);

            recuperarDadosSalvos(
                    marcacao,
                    salvasPorPosicao.get(chave)
            );

            marcacoesPorPosicao.put(chave, marcacao);
        }

        int adicionais = 0;

        for (Marcacao marcacao : marcacoesSqlite) {

            String chave = gerarChave(marcacao);

            if (!marcacoesPorPosicao.containsKey(chave)) {

                recuperarDadosSalvos(
                        marcacao,
                        salvasPorPosicao.get(chave)
                );

                livro.adicionarMarcacao(marcacao);

                marcacoesPorPosicao.put(chave, marcacao);

                adicionais++;
            }
        }

        return adicionais;
    }

    private void recuperarDadosSalvos(
            Marcacao atual, Marcacao salva) {

        if (salva != null) {

            atual.setIdMarcacao(salva.getIdMarcacao());
            atual.setTexto(salva.getTexto());
        }
    }
}