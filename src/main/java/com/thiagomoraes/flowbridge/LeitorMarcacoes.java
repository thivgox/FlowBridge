package com.thiagomoraes.flowbridge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Path;

public class LeitorMarcacoes {

    private final ObjectMapper mapper = new ObjectMapper();

    public void lerMarcacoes(Path arquivoMarcacoes, Livro livroAtual)
            throws IOException {
        JsonNode raiz= mapper.readTree(arquivoMarcacoes.toFile());
        JsonNode registros = raiz.path("payload").path("records");


        for(JsonNode registro: registros){

            String tipoRegistro = registro.path("type").asText();
            //String idMarcacao = registro.path("annotationId").asText();
            //Long posicaoInicial = registro.path("startPosition").asLong();
            //String dataCriacao = registro.path("creationTime").asText();

            if ("kindle.most_recent_read".equals(tipoRegistro)) {
                long posicao = registro.path("location").asLong();
                livroAtual.setUltimaPosicaoLeitura(posicao);

            }else if("kindle.bookmark".equals(tipoRegistro)||
                    "kindle.highlight".equals(tipoRegistro)){

                String idMarcacao = registro.path("annotationId").asText();
                Long posicaoInicial = registro.path("startPosition").asLong();
                String dataCriacao = registro.path("creationTime").asText();

                Long posicaoFinal = null;

                if(registro.hasNonNull("endPosition")){
                    posicaoFinal = registro.path("endPosition").asLong();
                }
                if (idMarcacao == null || idMarcacao.isBlank()) {
                    idMarcacao = "local:" + tipoRegistro
                            + ":" + posicaoInicial
                            + ":" + posicaoFinal;
                }
                Marcacao marcacaoAtual = new Marcacao(idMarcacao, tipoRegistro, posicaoInicial,
                        posicaoFinal, dataCriacao,null);
                livroAtual.adicionarMarcacao(marcacaoAtual);

            }


        }




    }
}

