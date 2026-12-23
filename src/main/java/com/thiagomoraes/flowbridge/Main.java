package com.thiagomoraes.flowbridge;
import org.xml.sax.SAXException;
import java.net.http.HttpResponse;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Main {
    public static void main(String[] args)
            throws IOException, ParserConfigurationException,
            SAXException, InterruptedException {
        System.out.println("FlowBridge init");
        ClienteExtrator extrator = new ClienteExtrator();
        HttpResponse<String> resposta = extrator.verificarStatus();

        System.out.println("Status HTTP: " + resposta.statusCode());
        System.out.println("Resposta API: " + resposta.body());

        LocalizadorArquivos localizador = new LocalizadorArquivos();
        Path arquivo = localizador.localizarMetadados();
        LeitorMetadados leitorMetadados = new LeitorMetadados();

        List<Livro> biblioteca = leitorMetadados.lerLivros(arquivo);
        System.out.println("Livros cadastrados: " + biblioteca.size());
        Map<String, List<Livro>> livrosPorAutor = new HashMap<>();

        LeitorMarcacoes leitorMarcacoes = new LeitorMarcacoes();
        for (int i = 0; i < biblioteca.size(); i++) {
            Livro livroAtual = biblioteca.get(i);
            String autor = livroAtual.getAutor();
            if (!livrosPorAutor.containsKey(autor)) {
                livrosPorAutor.put(autor, new ArrayList<>());

            }
            livrosPorAutor.get(autor).add(livroAtual);
        }


        int arquivosEncontrados = 0;
        int arquivosAusentes = 0;
        boolean testeRealizado = false;

        for (String autor : livrosPorAutor.keySet()) {
            System.out.println("autor: " + autor);
            List<Livro> livrosDoAutor = livrosPorAutor.get(autor);


            for (Livro livroAtual : livrosDoAutor) {
                System.out.println("livro: " + livroAtual);

                Path arquivoLivro = localizador.localizarArquivo(livroAtual);
                Path arquivoMarcacoes = localizador.localizarMarcacoes(livroAtual);
                boolean possuiArquivo = Files.exists(arquivoMarcacoes);
                boolean possuiArquivoLivro = Files.exists(arquivoLivro);
                if (possuiArquivoLivro) {

                    Long tamanho = Files.size(arquivoLivro);
                    System.out.println("tmanho livro" + tamanho + "bytes");

                    try (InputStream entrada = Files.newInputStream(arquivoLivro)) {
                        byte[] cabecalho = entrada.readNBytes(4);
                        String assinatura = new String(cabecalho, StandardCharsets.US_ASCII);
                        System.out.println("Assinatura do arquivo: " + assinatura);

                    }

                }

                if (possuiArquivo) {

                    leitorMarcacoes.lerMarcacoes(arquivoMarcacoes, livroAtual);
                    if(!testeRealizado && possuiArquivoLivro){
                        for(Marcacao marcacao : livroAtual.getMarcacoes()){
                            if("kindle.highlight".equals(marcacao.getTipo())
                                    && marcacao.getPosicaoInicial() != null
                                    && marcacao.getPosicaoFinal() != null
                                    && marcacao.getPosicaoFinal() > marcacao.getPosicaoInicial()) {

                                HttpResponse<String> respostaExtracao =
                                        extrator.extrair(livroAtual, marcacao);

                                System.out.println("Status extração: " + respostaExtracao.statusCode());
                                System.out.println("Resposta extração: " + respostaExtracao.body());

                                testeRealizado = true;
                                break;
                            }
                        }
                    }
                    System.out.println("Highlights: " + livroAtual.getQuantidadeHighlights());
                    System.out.println("Bookmarks: " + livroAtual.getQuantidadeBookmarks());
                    System.out.println("Total de marcações: " + livroAtual.getQuantidadeMarcacao());
                    System.out.println("Última posição: " + livroAtual.getUltimaPosicaoLeitura());

                    arquivosEncontrados++;

                } else {
                    arquivosAusentes++;
                }
            }
        }

        System.out.println("Arquivos encontrados: " + arquivosEncontrados);
        System.out.println("Arquivos ausentes: " + arquivosAusentes);

        Path arquivoWeb = Path.of(
                System.getProperty("user.home"),
                "Downloads",
                "biblioteca-kindle.json"
        );

        LeitorBibliotecaWeb leitorWeb = new LeitorBibliotecaWeb();
        List<Livro> livrosWeb = leitorWeb.lerLivros(arquivoWeb);
        System.out.println("total livros: " + livrosWeb.size());

        for(Livro livro : livrosWeb){
            System.out.println(livro.getTitulo());
            System.out.println("highlights: " + livro.getQuantidadeHighlights());
        }
    }
}

