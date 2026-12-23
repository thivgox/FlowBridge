package com.thiagomoraes.flowbridge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;


public class LeitorBibliotecaWeb {
    public List<Livro> lerLivros(Path arquivo) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        JsonNode registros = mapper.readTree(arquivo.toFile());
        List<Livro> livros = new ArrayList<>();

        for(JsonNode registro : registros) {
            String titulo = registro.path("titulo").asText();
            String autor = registro.path("autor").asText();
            String idLivro = registro.path("idLivro").asText();

            Livro livroAtual = new Livro(titulo, autor, idLivro);
            JsonNode marcacaoes = registro.path("marcacaoes");

            for(JsonNode marcacao : marcacaoes) {
                String idMarcacao = marcacao.path("idMarcacao").asText(null);
                String tipo = marcacao.path("tipo").asText(null);
                String texto = marcacao.path("texto").asText(null);

                Marcacao marcacaoAtual = new Marcacao(
                        idMarcacao,
                        tipo,
                        null,
                        null,
                        null,
                        texto
                );

            livroAtual.adicionarMarcacao(marcacaoAtual);

            }
            livros.add(livroAtual);
        }

        return livros;
    }

}
