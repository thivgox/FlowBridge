package com.thiagomoraes.flowbridge;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.io.IOException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import java.util.Map;
import java.util.HashMap;
import java.time.Duration;

public class ClienteExtrator {

    private final HttpClient cliente = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .build();
    private final ObjectMapper mapper = new ObjectMapper();


    public  HttpResponse<String> extrair(Livro livro, Marcacao marcacao)
            throws IOException, InterruptedException  {
        ObjectNode corpo = mapper.createObjectNode();

        corpo.put("idLivro", livro.getIdLivro());
        corpo.put("idMarcacao", marcacao.getIdMarcacao());
        corpo.put("posicaoInicial", marcacao.getPosicaoInicial());
        corpo.put("posicaoFinal", marcacao.getPosicaoFinal());

        HttpRequest requisicao = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:8000/extrair"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(corpo.toString()))
                .build();

        return cliente.send(
                requisicao,
                HttpResponse.BodyHandlers.ofString()
        );

    }

    public HttpResponse<String> verificarStatus()
            throws IOException, InterruptedException {

        HttpRequest requisicao = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:8000/health"))
                .timeout(Duration.ofSeconds(2))
                .GET()
                .build();


        return cliente.send(
                requisicao,
                HttpResponse.BodyHandlers.ofString()
        );
    }

    public int extrairLote(Livro livro)
        throws IOException, InterruptedException {
        ObjectNode corpo = mapper.createObjectNode();

        corpo.put("idLivro", livro.getIdLivro());
        ArrayNode marcacoes  = corpo.putArray("marcacoes");

        Map<String, Marcacao> marcacaoesPorId = new HashMap<>();
        for(Marcacao marcacao : livro.getMarcacoes()) {
            if ("kindle.highlight".equals(marcacao.getTipo())
                    && marcacao.getPosicaoInicial() != null
                    && marcacao.getPosicaoFinal() != null
                    && marcacao.getPosicaoInicial() >= 0
                    && marcacao.getPosicaoFinal() >= marcacao.getPosicaoInicial()
                    && (marcacao.getTexto() == null
                    || marcacao.getTexto().isBlank())) {

                ObjectNode item = marcacoes.addObject();
                item.put("idMarcacao", marcacao.getIdMarcacao());
                item.put("posicaoInicial", marcacao.getPosicaoInicial());
                item.put("posicaoFinal", marcacao.getPosicaoFinal());

                marcacaoesPorId.put(marcacao.getIdMarcacao(), marcacao);
                }
            }
        if(marcacoes.isEmpty()){
            return 0;
        }
        HttpRequest requisicao = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:8000/extrair-lote"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(corpo.toString()))
                .build();

        HttpResponse<String> resposta = cliente.send(
                requisicao,
                HttpResponse.BodyHandlers.ofString()
        );
        if(resposta.statusCode() != 200){
            throw new IOException(
                    "erro na extracao http" + resposta.statusCode()
            );
        }

        JsonNode resultado = mapper.readTree(resposta.body());
        int quantidadeExtraida = 0;

        for (JsonNode resgistro : resultado.path("marcacoes")) {

            String id = resgistro.path("idMarcacao").asText();
            Marcacao marcacao = marcacaoesPorId.get(id);

            if(marcacao != null
            && "extraido".equals(resgistro.path("status").asText())){
               marcacao.setTexto(resgistro.path("texto").asText());
                quantidadeExtraida++;
            }
        }

        return quantidadeExtraida;

    }
}