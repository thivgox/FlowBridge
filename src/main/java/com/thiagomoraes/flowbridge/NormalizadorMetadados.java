package com.thiagomoraes.flowbridge;

import java.util.Locale;
import java.util.regex.Pattern;

public class NormalizadorMetadados {
    public String normalizarAutor(String autor){
        if(autor== null){
            return "";

        }
        return autor.replaceFirst("^De:\\s*", "").strip();
    }

    public String normalizarTitulo(String tituloOriginal, String autorOriginal){

        String titulo = tituloOriginal.strip();

        if(titulo.toLowerCase(Locale.ROOT)
                .replace("’", "'")
                .endsWith("anna's archive")
                && titulo.contains(" -- ")){

            titulo = titulo.split(" -- ", 2)[0];
        }
        titulo = titulo.replaceFirst("(?i)\\s*\\((?:Z-Library|z-library\\.sk,\\s*1lib\\.sk,\\s*z-lib\\.sk)\\)\\s*(?:\\(\\d+\\))?$",
                ""
        );

        titulo = titulo.replaceFirst("(?iu)\\s*\\((?:Clássicos da literatura mundial|Portuguese Edition|Spanish Edition)\\)$",
                ""
        );
        String autor = normalizarAutor(autorOriginal);

        if(!autor.isBlank()){
            titulo = titulo.replaceFirst(
                    "(?iu)\\s*\\(" + Pattern.quote(autor) + "\\)$",
                    ""
            );
        }
        return titulo.strip();
    }
}
