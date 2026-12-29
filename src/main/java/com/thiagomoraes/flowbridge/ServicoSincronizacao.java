package com.thiagomoraes.flowbridge;

import org.xml.sax.SAXException;
import java.net.http.HttpResponse;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;


public class ServicoSincronizacao {

    private final GerenciadorApiPython api;
    public ServicoSincronizacao(GerenciadorApiPython api) {
        this.api = api;
    }

    private void sincronizarKindle(Path vault)
            throws IOException,
            ParserConfigurationException,
            SAXException,
            InterruptedException,
            SQLException {

        BancoDados banco = new BancoDados();
        banco.inicializar();
        System.out.println("Banco de dados inicializado");

        ClienteExtrator extrator = new ClienteExtrator();
        verificarApi(extrator);

        LocalizadorArquivos localizador = new LocalizadorArquivos();
        List<Livro> biblioteca = importarBibliotecaLocal(
                localizador,
                banco,
                extrator
        );

        List<Livro> livrosWeb = importarBibliotecaWeb(localizador);
        persistirBiblioteca(banco, biblioteca, livrosWeb);
        ConsolidadorBiblioteca consolidador =
                new ConsolidadorBiblioteca();

        List<Livro> bibliotecaCompleta =
                consolidador.consolidar(biblioteca, livrosWeb);
        exportarObsidian(vault, banco);
        System.out.println("Biblioteca consolidada: " + bibliotecaCompleta.size());
    }

    private List<Livro> importarBibliotecaWeb(LocalizadorArquivos localizador)
        throws IOException {

        Path arquivoWeb = localizador.localizarImportacaoWeb();

        LeitorBibliotecaWeb leitorWeb = new LeitorBibliotecaWeb();

        return leitorWeb.lerLivros(arquivoWeb);
    }

    private void verificarApi(ClienteExtrator extrator)
            throws IOException, InterruptedException {

        HttpResponse<String> resposta = extrator.verificarStatus();

        System.out.println("Status HTTP: " + resposta.statusCode());
        System.out.println("Resposta API: " + resposta.body());

        if(resposta.statusCode() != 200) {
            throw new IOException(
                "API indisponivel Status HTTP: " + resposta.statusCode()
            );
        }
    }

    private List<Livro> importarBibliotecaLocal(
            LocalizadorArquivos localizador,
            BancoDados banco,
            ClienteExtrator extrator
    ) throws IOException, SQLException,
            ParserConfigurationException,
            SAXException, InterruptedException {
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


        int arquivosEncontrados = 0;
        int arquivosAusentes = 0;
        int totalTextosExtraidos = 0;

        int totalAdicionaisSqlite = 0;

        ConsolidadorMarcacoes consolidadorMarcacoes =
                new ConsolidadorMarcacoes();


        LeitorMarcacoes leitorMarcacoes = new LeitorMarcacoes();
        for (Livro livroAtual : biblioteca) {
            System.out.println("livro: " + livroAtual);

            Path arquivoLivro = localizador.localizarArquivo(livroAtual);
            Path arquivoMarcacoes = localizador.localizarMarcacoes(livroAtual);
            boolean possuiArquivo = Files.exists(arquivoMarcacoes);
            boolean possuiArquivoLivro = Files.exists(arquivoLivro);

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

        System.out.println(
                "Total de marcações exclusivas do SQLite: "
                        + totalAdicionaisSqlite
        );

        System.out.println("Arquivos encontrados: " + arquivosEncontrados);
        System.out.println("Arquivos ausentes: " + arquivosAusentes);
        System.out.println("Total de textos extraídos: " + totalTextosExtraidos);
        return biblioteca;
    }

    private void persistirBiblioteca(
            BancoDados banco,
            List<Livro> biblioteca,
            List<Livro> livrosWeb
    ) throws SQLException, IOException {

        banco.salvarLivros(livrosWeb, "EBOK");
        banco.salvarLivros(biblioteca, "PDOC");

        banco.salvarMarcacoes(livrosWeb);
        banco.salvarMarcacoes(biblioteca);

        System.out.println("Biblioteca persistida no SQLite");
    }

    private void exportarObsidian(
            Path vault,
            BancoDados banco
    ) throws IOException, SQLException {

        ExportadorObsidianV1 exportador =
                new ExportadorObsidianV1();

        exportador.exportar(vault, banco, true);
    }

    public void sincronizar(Path vault)
            throws IOException,
            ParserConfigurationException,
            SAXException,
            InterruptedException,
            SQLException {

        try (BloqueioSincronizacao bloqueio =
                     new BloqueioSincronizacao(vault)) {

            ServicoGit git = new ServicoGit();

            ResolvedorConflitos resolvedor =
                    new ResolvedorConflitos(
                            git,
                            new UltimaAlteracaoPrevalece()
                    );

            ServicoMerge merge = new ServicoMerge(git, resolvedor);

            git.validarRepositorio(vault);

            git.registrarAlteracoes(vault);

            System.out.println(git.atualizarReferencias(vault));

            merge.integrar(vault);

            System.out.println(git.enviarAlteracoes(vault));

            api.garantirDisponibilidade();

            sincronizarKindle(vault);

            git.validarRepositorio(vault);

            git.registrarAlteracoes(vault);

            System.out.println(git.enviarAlteracoes(vault));
        }
    }
}