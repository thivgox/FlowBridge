package com.thiagomoraes.flowbridge;

import java.sql.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import org.sqlite.SQLiteConfig;

public class BancoDados {

    private final Path arquivoBanco =
            Path.of("dados", "flowbridge.db").toAbsolutePath();

    public Connection conectar()
        throws SQLException, IOException  {
        Files.createDirectories(arquivoBanco.getParent());
        SQLiteConfig config = new SQLiteConfig();
        config.enforceForeignKeys(true);

        return DriverManager.getConnection(
                "jdbc:sqlite:" + arquivoBanco, config.toProperties()
        );
    }

    public void inicializar() throws SQLException, IOException {

        try (Connection con = conectar();
             Statement comando = con.createStatement()) {

            comando.execute("""
                CREATE TABLE IF NOT EXISTS livros (
                    id_livro TEXT PRIMARY KEY NOT NULL,
                    titulo TEXT NOT NULL,
                    autor TEXT,
                    origem TEXT NOT NULL
                )
                """);

            comando.execute("""
                CREATE TABLE IF NOT EXISTS marcacoes (
                    id_marcacao TEXT NOT NULL,
                    id_livro TEXT NOT NULL,
                    tipo TEXT NOT NULL,
                    texto TEXT,
                    posicao_inicial INTEGER,
                    posicao_final INTEGER,
                    data_criacao TEXT,
                    data_exclusao TEXT,
                    PRIMARY KEY (id_livro, id_marcacao),
                    FOREIGN KEY (id_livro) REFERENCES livros(id_livro)
                )
                """);
            comando.execute("""
                    CREATE TABLE IF NOT EXISTS exportacoes_obsidian (
                        id_livro TEXT NOT NULL,
                        id_marcacao TEXT NOT NULL,
                        data_exportacao TEXT DEFAULT CURRENT_TIMESTAMP,
                        PRIMARY KEY (id_livro, id_marcacao),
                        FOREIGN KEY (id_livro, id_marcacao)
                            REFERENCES marcacoes(id_livro, id_marcacao)
                    )
                    """);
        }
    }

    public void salvarLivros(List<Livro> livros, String origem) throws SQLException, IOException {

        String sql = """ 
                 INSERT INTO livros (id_livro, titulo, autor, origem)
                            VALUES (?, ?, ?, ?)
                            ON CONFLICT(id_livro) DO UPDATE SET
                                titulo = excluded.titulo,
                                autor = excluded.autor,
                                origem = excluded.origem
                """;

        try (Connection con = conectar();
            PreparedStatement comando = con.prepareStatement(sql)) {

            for(Livro livro : livros) {
                comando.setString(1, livro.getIdLivro());
                comando.setString(2, livro.getTitulo());
                comando.setString(3, livro.getAutor());
                comando.setString(4, origem);

                comando.executeUpdate();
            }
        }
    }

    public void salvarMarcacoes(List<Livro> livros)
            throws SQLException, IOException {

        String sql = """
            INSERT INTO marcacoes (
                id_marcacao,
                id_livro,
                tipo,
                texto,
                posicao_inicial,
                posicao_final,
                data_criacao
            )
            VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(id_livro, id_marcacao) DO UPDATE SET
                tipo = excluded.tipo,
                texto = COALESCE(excluded.texto, marcacoes.texto),
                posicao_inicial = COALESCE(
                    excluded.posicao_inicial, marcacoes.posicao_inicial
                ),
                posicao_final = COALESCE(
                    excluded.posicao_final, marcacoes.posicao_final
                ),
                data_criacao = COALESCE(
                    excluded.data_criacao, marcacoes.data_criacao
                )
            """;

        try (Connection con = conectar();
             PreparedStatement comando = con.prepareStatement(sql)) {

            for (Livro livro : livros) {

                for (Marcacao marcacao : livro.getMarcacoes()) {

                    comando.setString(1, marcacao.getIdMarcacao());
                    comando.setString(2, livro.getIdLivro());
                    comando.setString(3, marcacao.getTipo());
                    comando.setString(4, marcacao.getTexto());
                    comando.setObject(5, marcacao.getPosicaoInicial());
                    comando.setObject(6, marcacao.getPosicaoFinal());
                    comando.setString(7, marcacao.getDataCriacao());

                    comando.executeUpdate();
                }
            }
        }
    }

    public int registrarExportacoes(String idLivro, List<String> ids)
            throws SQLException, IOException {

        String sql = """
            INSERT INTO exportacoes_obsidian (id_livro, id_marcacao)
            VALUES (?, ?)
            ON CONFLICT(id_livro, id_marcacao) DO NOTHING
            """;

        int quantidade = 0;

        try (Connection con = conectar();
             PreparedStatement comando = con.prepareStatement(sql)) {

            for (String id : ids) {
                comando.setString(1, idLivro);
                comando.setString(2, id);

                quantidade += comando.executeUpdate();
            }
        }

        return quantidade;
    }

    public Set<String> buscarIdsExportados(String idLivro)
            throws SQLException, IOException {

        String sql = """
            SELECT id_marcacao
            FROM exportacoes_obsidian
            WHERE id_livro = ?
            """;

        Set<String> ids = new HashSet<>();

        try (Connection con = conectar();
             PreparedStatement comando = con.prepareStatement(sql)) {

            comando.setString(1, idLivro);

            try (ResultSet resultado = comando.executeQuery()) {
                while (resultado.next()) {
                    ids.add(resultado.getString("id_marcacao"));
                }
            }
        }

        public List<Marcacao> buscarMarcacoesSalvas(String idLivro)
        throws SQLException, IOException {

            String sql = """
            SELECT id_marcacao, tipo, texto,
                   posicao_inicial, posicao_final, data_criacao
            FROM marcacoes
            WHERE id_livro = ?
            """;

            List<Marcacao> marcacoes = new ArrayList<>();

            try (Connection con = conectar();
                 PreparedStatement comando = con.prepareStatement(sql)) {

                comando.setString(1, idLivro);

                try (ResultSet resultado = comando.executeQuery()) {

                    while (resultado.next()) {

                        Long inicio = resultado.getLong("posicao_inicial");

                        if (resultado.wasNull()) {
                            inicio = null;
                        }

                        Long fim = resultado.getLong("posicao_final");

                        if (resultado.wasNull()) {
                            fim = null;
                        }

                        Marcacao marcacao = new Marcacao(
                                resultado.getString("id_marcacao"),
                                resultado.getString("tipo"),
                                inicio,
                                fim,
                                resultado.getString("data_criacao"),
                                resultado.getString("texto")
                        );

                        marcacoes.add(marcacao);
                    }
                }
            }

        }
        return marcacoes;

        return ids;
    }
}




