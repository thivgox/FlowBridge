package com.thiagomoraes.flowbridge;

import java.nio.file.Path;

public class LocalizadorArquivos{
    private final Path pastaKindle;

    public LocalizadorArquivos(){
        String usuario = System.getProperty("user.home");
        this.pastaKindle = Path.of(
                usuario,
                "AppData",
                "Local",
                "Packages",
                "AMZNKindle.AmazonKindleReadingApp_m1sc522ngdk36",
                "LocalState",
                "Classic"
        );
    }

    public Path localizarMetadados(){
        return pastaKindle
                .resolve("Data")
                .resolve("Cache")
                .resolve("KindleSyncMetadataCache.xml");
    }
    public Path localizarMarcacoes(Livro livro){
        String nomeDaPasta = livro.getIdLivro()+"_PDOC";
        return pastaKindle
                .resolve("Content")
                .resolve(nomeDaPasta)
                .resolve(nomeDaPasta + ".mbpV2");
    }

    public Path localizarArquivo(Livro livro){
        String nomeDaPasta = livro.getIdLivro()+"_PDOC";
        return pastaKindle
                .resolve("Content")
                .resolve(nomeDaPasta)
                .resolve(nomeDaPasta + ".azw");
    }

}
