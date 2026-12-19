package com.thiagomoraes.readwisethi;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.io.IOException;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.util.Map;
import java.util.HashMap;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import org.xml.sax.SAXException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
public class Main {
    public static void main(String[] args)
            throws IOException, ParserConfigurationException, SAXException {
        System.out.println("readWiseThi init");


        String usuario = System.getProperty("user.home");
        Path pastaKindle = Path.of(
                usuario,
                "AppData",
                "Local",
                "Packages",
                "AMZNKindle.AmazonKindleReadingApp_m1sc522ngdk36",
                "LocalState",
                "Classic"
        );
        Path arquivo = pastaKindle
                .resolve("Data")
                .resolve("Cache")
                .resolve("KindleSyncMetadataCache.xml");

        Path pastaConteudo = pastaKindle.resolve("Content");

        DocumentBuilderFactory fabrica = DocumentBuilderFactory.newInstance();
        DocumentBuilder leitor = fabrica.newDocumentBuilder();
        Document documento = leitor.parse(arquivo.toFile());
        NodeList registrosXml  = documento.getElementsByTagName("meta_data");


        List<Livro> biblioteca = new ArrayList<>();

        for (int i = 0; i < registrosXml.getLength(); i++) {
            Element livro= (Element) registrosXml.item(i);
            String titulo = extrairInformacoes(livro,"title");
            String autor = extrairInformacoes(livro,"author");
            String asin = extrairInformacoes(livro,"ASIN");
            String tipoDeConteudo= extrairInformacoes(livro,"cde_contenttype");

            if("PDOC".equals(tipoDeConteudo)) {
                Livro livroAtual = new Livro(titulo, autor, asin);
                biblioteca.add(livroAtual);
            }
        }

        System.out.println("Livros cadastrados: " + biblioteca.size());
        Map<String, List<Livro>> livrosPorAutor = new HashMap<>();
        ObjectMapper mapper = new ObjectMapper();
        for(int i = 0; i < biblioteca.size(); i++){
            Livro livroAtual = biblioteca.get(i);
            String autor = livroAtual.getAutor();
            if(!livrosPorAutor.containsKey(autor)){
                livrosPorAutor.put(autor, new ArrayList<>());

            }
            livrosPorAutor.get(autor).add(livroAtual);
        }


        int arquivosEncontrados= 0;
        int arquivosAusentes = 0;

        for(String autor: livrosPorAutor.keySet()){
            System.out.println("autor: " + autor);
            List<Livro> livrosDoAutor = livrosPorAutor.get(autor);


            for (Livro livroAtual :livrosDoAutor){
                System.out.println("livro: " + livroAtual);

                String asin = livroAtual.getIdLivro();
                String nomeDaPasta= asin + "_PDOC";
                String nomeDoArquivo= nomeDaPasta + ".mbpV2" ;
                String nomeArquivoLivro= nomeDaPasta + ".azw";
                Path arquivoLivro = pastaConteudo
                        .resolve(nomeDaPasta)
                        .resolve(nomeArquivoLivro);

                Path arquivoMarcacoes = pastaConteudo
                        .resolve(nomeDaPasta)
                        .resolve(nomeDoArquivo);

                boolean possuiArquivo = Files.exists(arquivoMarcacoes);
                boolean possuiArquivoLivro = Files.exists(arquivoLivro);
                if (possuiArquivoLivro) {

                    Long tamanho   = Files.size(arquivoLivro);
                    System.out.println("tmanho livro"+ tamanho + "bytes");

                    try(InputStream entrada = Files.newInputStream(arquivoLivro)){
                        byte[] cabecalho = entrada.readNBytes(4);
                        String assinatura = new String(cabecalho,StandardCharsets.US_ASCII);
                        System.out.println("Assinatura do arquivo: " + assinatura);

                    }

                }

                if(possuiArquivo){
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
                            Marcacao marcacaoAtual = new Marcacao(idMarcacao, tipoRegistro, posicaoInicial,
                                    posicaoFinal, dataCriacao,null);
                            livroAtual.adicionarMarcacao(marcacaoAtual);

                        }


                    }


                    System.out.println("Highlights: " + livroAtual.getQuantidadeHighlights());
                    System.out.println("Bookmarks: " + livroAtual.getQuantidadeBookmarks());
                    System.out.println("Total de marcações: " + livroAtual.getQuantidadeMarcacao());
                    System.out.println("Última posição: " + livroAtual.getUltimaPosicaoLeitura());

                }

                if (possuiArquivo){
                    arquivosEncontrados++;
                }else {
                    arquivosAusentes++;
                }

            }

        }


        System.out.println("Arquivos encontrados: " + arquivosEncontrados);
        System.out.println("Arquivos ausentes: " + arquivosAusentes);
    }
    private static String extrairInformacoes(Element elementoXml, String tag){
        String informacao = elementoXml.getElementsByTagName(tag).item(0).getTextContent();
        return informacao;


    }

}
