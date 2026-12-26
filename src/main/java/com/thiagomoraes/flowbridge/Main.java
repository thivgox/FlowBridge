package com.thiagomoraes.flowbridge;
import org.xml.sax.SAXException;
import java.net.http.HttpResponse;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


public class Main {
    public static void main(String[] args)
            throws IOException, ParserConfigurationException,
            SAXException, InterruptedException, SQLException {

        System.out.println("FlowBridge init");

        BancoDados banco = new BancoDados();
        banco.inicializar();

        System.out.println("Banco de dados inicializado");
        ClienteExtrator extrator = new ClienteExtrator();
        HttpResponse<String> resposta = extrator.verificarStatus();

        System.out.println("Status HTTP: " + resposta.statusCode());
        System.out.println("Resposta API: " + resposta.body());

        LocalizadorArquivos localizador = new LocalizadorArquivos();
        Path bancoKindle = localizador.localizarBancoKindle();

        LeitorMarcacoesSqlite leitorSqlite = new LeitorMarcacoesSqlite();

        Map<String, List<Marcacao>> marcacoesSqlite =
                leitorSqlite.lerMarcacoes(bancoKindle);

        int totalSqlite = 0;

        for (List<Marcacao> marcacoes : marcacoesSqlite.values()) {
            totalSqlite += marcacoes.size();
        }

        System.out.println("Marcações do SQLite Kindle: " + totalSqlite);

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
        int totalTextosExtraidos = 0;

        int totalAdicionaisSqlite = 0;

        ConsolidadorMarcacoes consolidadorMarcacoes =
                new ConsolidadorMarcacoes();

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

                    leitorMarcacoes.lerMarcacoes(
                            arquivoMarcacoes, livroAtual
                    );

                    arquivosEncontrados++;

                } else {

                    arquivosAusentes++;
                }

                List<Marcacao> marcacoesSalvas =
                        banco.buscarMarcacoesSalvas(
                                livroAtual.getIdLivro()
                        );

                List<Marcacao> registrosSqlite =
                        marcacoesSqlite.getOrDefault(
                                livroAtual.getIdLivro(),
                                List.of()
                        );

                int adicionais = consolidadorMarcacoes.consolidar(
                        livroAtual,
                        registrosSqlite,
                        marcacoesSalvas
                );

                totalAdicionaisSqlite += adicionais;

                if (adicionais > 0) {
                    System.out.println(
                            "Marcações exclusivas do SQLite: " + adicionais
                    );
                }

                if (possuiArquivoLivro
                        && livroAtual.getQuantidadeHighlights() > 0) {

                    try {

                        int quantidadeExtraida =
                                extrator.extrairLote(livroAtual);

                        totalTextosExtraidos += quantidadeExtraida;

                        System.out.println(
                                "Textos extraídos: " + quantidadeExtraida
                        );

                    } catch (IOException e) {

                        System.out.println(
                                "Falha na extração: " + e.getMessage()
                        );
                    }
                }

                System.out.println("Highlights: "
                        + livroAtual.getQuantidadeHighlights());

                System.out.println("Bookmarks: "
                        + livroAtual.getQuantidadeBookmarks());

                System.out.println("Total de marcações: "
                        + livroAtual.getQuantidadeMarcacao());

                System.out.println("Última posição: "
                        + livroAtual.getUltimaPosicaoLeitura());

            }
        }

        System.out.println("Arquivos encontrados: " + arquivosEncontrados);
        System.out.println("Arquivos ausentes: " + arquivosAusentes);
        System.out.println("Total de textos extraídos: " + totalTextosExtraidos);
        Path arquivoWeb = localizador.localizarImportacaoWeb();

        LeitorBibliotecaWeb leitorWeb = new LeitorBibliotecaWeb();
        List<Livro> livrosWeb = leitorWeb.lerLivros(arquivoWeb);
        banco.salvarLivros(livrosWeb, "EBOK");
        banco.salvarLivros(biblioteca, "PDOC");

        System.out.println("Biblioteca persistida no SQLite");
        System.out.println("total livros: " + livrosWeb.size());
        banco.salvarMarcacoes(livrosWeb);
        banco.salvarMarcacoes(biblioteca);

        ConsolidadorBiblioteca consolidador = new ConsolidadorBiblioteca();
        List<Livro> bibliotecaCompleta =
                consolidador.consolidar(biblioteca,livrosWeb);


        for(Livro livro : livrosWeb){
            System.out.println(livro.getTitulo());
            System.out.println("highlights: " + livro.getQuantidadeHighlights());
        }

        Path vault = Path.of(
                System.getProperty("user.home"),
                "OneDrive",
                "Documentos",
                "Obsidian Vault"
        );
        MigradorExportacoes migrador = new MigradorExportacoes();

        int exportacoesMigradas = migrador.migrar(vault, banco);

        System.out.println("Exportações migradas: " + exportacoesMigradas);

        ExportadorObsidian exportador = new ExportadorObsidian();

        int livrosExportados = 0;

        for (Livro livro : bibliotecaCompleta) {
            if (livro.getMarcacoes().stream().anyMatch(marcacao ->
                    "kindle.highlight".equals(marcacao.getTipo())
                            && marcacao.getTexto() != null
                            && !marcacao.getTexto().isBlank())) {
                try {
                    exportador.exportarLivro(livro, vault, banco);                    livrosExportados++;
                }catch (FileAlreadyExistsException e){
                    System.out.println(
                            "arq nao atualizado" + livro.getTitulo()
                    );
                }
            }
        }
        System.out.println("Livros processados: " + livrosExportados);

        System.out.println(
                "Total de marcações exclusivas do SQLite: "
                        + totalAdicionaisSqlite
        );
        System.out.println("Biblioteca consolidada: " + bibliotecaCompleta.size());
    }
}


