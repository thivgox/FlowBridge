package com.thiagomoraes.flowbridge;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.io.IOException;
import java.time.Duration;

public class ClienteClassificador {

    private final HttpClient cliente = HttpClient.newHttpClient();
    private final ObjectMapper mapper = new ObjectMapper();

    public JsonNode classificar(
            String texto,
            String tituloLivro,
            String autor
    ) throws IOException, InterruptedException {

        ObjectNode corpo = mapper.createObjectNode();

        corpo.put("texto", texto);
        corpo.put("tituloLivro", tituloLivro);
        corpo.put("autor", autor);

        HttpRequest requisicao = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:8000/classificar"))
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(150))
                .POST(
                        HttpRequest.BodyPublishers.ofString(
                                corpo.toString()
                        )
                )
                .build();

        HttpResponse<String> resposta = cliente.send(
                requisicao,
                HttpResponse.BodyHandlers.ofString()
        );

        if (resposta.statusCode() != 200) {
            throw new IOException(
                    "Erro na classificacao: " + resposta.statusCode()
            );
        }

        return mapper.readTree(resposta.body());
    }
}