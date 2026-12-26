package com.thiagomoraes.flowbridge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.sqlite.SQLiteConfig;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class LeitorMarcacoesSqlite {

    private final ObjectMapper mapper = new ObjectMapper();

    public Map<String, List<Marcacao>> lerMarcacoes(Path arquivo)
            throws SQLException, IOException {

        Map<String, List<Marcacao>> marcacoesPorLivro = new HashMap<>();

        SQLiteConfig config = new SQLiteConfig();
        config.setReadOnly(true);

        String sql = """
                SELECT annotation_id, serialized_payload, created_time
                FROM server_view
                WHERE dataset IN (1, 2)
                """;

        try (Connection con = DriverManager.getConnection(
                "jdbc:sqlite:" + arquivo, config.toProperties());
             PreparedStatement comando = con.prepareStatement(sql);
             ResultSet resultado = comando.executeQuery()) {

            while (resultado.next()) {

                JsonNode registro = mapper.readTree(
                        resultado.getString("serialized_payload")
                );

                JsonNode livro = registro.path("book_data");

                if (!"PDOC".equals(livro.path("contentType").asText())) {
                    continue;
                }

                String idLivro = livro.path("asin").asText();

                String tipo = switch (registro.path("type").asText()) {
                    case "HIGHLIGHT" -> "kindle.highlight";
                    case "BOOKMARK" -> "kindle.bookmark";
                    default -> null;
                };

                if (tipo == null || idLivro.isBlank()) {
                    continue;
                }

                String idMarcacao =
                        "sqlite:" + resultado.getString("annotation_id");

                Long posicaoInicial = registro.path("start_position")
                        .path("shortPosition").asLong();

                Long posicaoFinal = null;

                if ("kindle.highlight".equals(tipo)) {
                    posicaoFinal = registro.path("end_position")
                            .path("shortPosition").asLong();
                }

                long criacao = resultado.getLong("created_time");

                String dataCriacao = null;

                if (criacao >= 946684800000L
                        && criacao < 4102444800000L) {

                    dataCriacao = Instant.ofEpochMilli(criacao).toString();
                }

                Marcacao marcacao = new Marcacao(
                        idMarcacao,
                        tipo,
                        posicaoInicial,
                        posicaoFinal,
                        dataCriacao,
                        null
                );

                marcacoesPorLivro
                        .computeIfAbsent(idLivro, id -> new ArrayList<>())
                        .add(marcacao);
            }
        }

        return marcacoesPorLivro;
    }
}