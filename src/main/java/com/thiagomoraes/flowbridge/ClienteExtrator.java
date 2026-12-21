package com.thiagomoraes.flowbridge;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.io.IOException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

public class ClienteExtrator {

    private final HttpClient cliente = HttpClient.newHttpClient();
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
                .GET()
                .build();

        return cliente.send(
                requisicao,
                HttpResponse.BodyHandlers.ofString()
        );
    }
}