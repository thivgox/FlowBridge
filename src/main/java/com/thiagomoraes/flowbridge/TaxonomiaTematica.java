package com.thiagomoraes.flowbridge;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public record TaxonomiaTematica(
        int versao,
        List<Macrotema> macrotemas,
        Map<String, String> definicoes
) {

    public record Macrotema(
            String id,
            String nome,
            List<String> temas
    ) {}

    public static TaxonomiaTematica carregar(Path arquivo)
            throws IOException {

        ObjectMapper mapper = new ObjectMapper();

        TaxonomiaTematica taxonomia = mapper.readValue(
                arquivo.toFile(),
                TaxonomiaTematica.class
        );

        taxonomia.validar();

        return taxonomia;
    }

    public Optional<Macrotema> buscarMacrotema(String tema) {

        for (Macrotema macrotema : macrotemas) {

            if (macrotema.temas().contains(tema)) {
                return Optional.of(macrotema);
            }
        }

        return Optional.empty();
    }

    private void validar() {

        Set<String> temasEncontrados = new HashSet<>();

        Set<String> idsEncontrados = new HashSet<>();

        for (Macrotema macrotema : macrotemas) {

            if (!idsEncontrados.add(macrotema.id())) {
                throw new IllegalArgumentException(
                        "Macrotema duplicado: " + macrotema.id()
                );
            }

            for (String tema : macrotema.temas()) {

                if (!temasEncontrados.add(tema)) {
                    throw new IllegalArgumentException(
                            "Tema duplicado: " + tema
                    );
                }
            }
        }

        if (!temasEncontrados.equals(definicoes.keySet())) {
            throw new IllegalArgumentException(
                    "Inconsistencia entre temas e definicoes"
            );
        }
    }
}