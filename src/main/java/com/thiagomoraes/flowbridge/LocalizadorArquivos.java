package com.thiagomoraes.flowbridge;
import java.nio.file.Files;
import java.io.IOException;
import java.util.Comparator;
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
    public Path localizarImportacaoWeb()throws IOException{
        Path pasta = Path.of("dados", "importacoes");

        try(var arquivos = Files.list(pasta)){
            return arquivos
                    .filter(Files::isRegularFile)
                    .filter(arquivo -> arquivo.getFileName()
                            .toString().matches("biblioteca_\\d{8}_\\d{6}\\.json"))
                    .max(Comparator.comparing(
                            arquivo -> arquivo.getFileName().toString()
                    ))
                    .orElseThrow(() ->
                            new IOException("nenhuma importacao encontrada"));

        }
    }

    public Path localizarBancoKindle() throws IOException {

        Path pasta = pastaKindle.getParent()
                .resolve("annotations")
                .resolve("internal");

        try (var arquivos = Files.walk(pasta, 2)) {

            var bancos = arquivos
                    .filter(Files::isRegularFile)
                    .filter(a -> a.getFileName().toString()
                            .equals("ksdk_annotation_v1.db"))
                    .toList();

            if (bancos.size() != 1) {
                throw new IOException(
                        "Quantidade inesperada de bancos Kindle: " + bancos.size()
                );
            }

            return bancos.get(0);
        }
    }
}
