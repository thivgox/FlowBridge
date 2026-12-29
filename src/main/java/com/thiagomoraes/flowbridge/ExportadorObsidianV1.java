package com.thiagomoraes.flowbridge;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.*;

/** Exporta o SQLite para livros, destaques individuais e temas. */
public class ExportadorObsidianV1 {
    private static final String INICIO = "<!-- flowbridge-inicio -->";
    private static final String FIM = "<!-- flowbridge-fim -->";
    private static final String PREFIXO_HASH = "<!-- flowbridge-v1-sha256: ";
    private static final String SEM_TEMA = "Sem classificação";
    private static final String PENDENTE = "Pendente de classificação";
    private static final Pattern HASH = Pattern.compile("^\\n<!-- flowbridge-v1-sha256: ([0-9a-f]{64}) -->\\n");
    private static final Pattern EMBED = Pattern.compile("!\\[\\[Marcacoes/(Destaque-[0-9a-f]{20})#\\^trecho\\]\\]");

    private record Chave(String livro, String marcacao) {}

    private static final class Destaque {
        final Chave chave;
        final String livro, autor, origem, texto, titulo, hashClassificado;
        final Integer classificavel;
        final boolean exportado;
        final List<String> temas = new ArrayList<>();

        Destaque(ResultSet rs) throws SQLException {
            chave = new Chave(rs.getString("id_livro"), rs.getString("id_marcacao"));
            livro = rs.getString("livro"); autor = rs.getString("autor");
            origem = rs.getString("origem"); texto = rs.getString("texto");
            titulo = rs.getString("titulo_classificacao");
            hashClassificado = rs.getString("texto_sha256");
            int valor = rs.getInt("classificavel");
            classificavel = rs.wasNull() ? null : valor;
            exportado = rs.getInt("exportado") == 1;
        }

        String nome() { return "Destaque-" + sha(chave.livro() + ":" + chave.marcacao()).substring(0, 20); }
        boolean atual() { return classificavel != null && sha(texto).equals(hashClassificado); }
        List<String> temasAtivos() {
            if (!atual()) return List.of(PENDENTE);
            return classificavel == 0 ? List.of(SEM_TEMA) : List.copyOf(temas);
        }
        String tituloAtivo() {
            if (!atual()) return "Destaque pendente de classificação";
            return classificavel == 1 ? titulo : "Destaque sem classificação";
        }
    }

    private record Alteracao(Path arquivo, String antes, String depois) {}
    private record Bloco(int inicio, int fim, String corpo) {}

    /** O teste independente usa somente o banco; a API Python nao precisa rodar. */
    public static void main(String[] args) throws IOException, SQLException {
        Path vault = Path.of(System.getProperty("user.home"), "OneDrive", "Documentos", "Obsidian Vault");
        boolean aplicar = false;
        for (String arg : args) {
            if (arg.equals("--aplicar")) aplicar = true;
            else if (arg.startsWith("--vault=")) vault = Path.of(arg.substring(8));
            else throw new IllegalArgumentException("Parametro desconhecido: " + arg);
        }
        if (!Files.isRegularFile(Path.of("dados", "flowbridge.db"))) throw new IOException("Banco nao encontrado");
        new ExportadorObsidianV1().exportar(vault, new BancoDados(), aplicar);
    }

    /** LEFT JOIN inclui novos destaques ainda sem classificacao. */
    private List<Destaque> ler(BancoDados banco) throws SQLException, IOException {
        String sql = """
            SELECT m.id_livro, m.id_marcacao, m.texto, l.titulo AS livro, l.autor, l.origem,
                   c.classificavel, c.titulo AS titulo_classificacao, c.texto_sha256,
                   t.tema, CASE WHEN e.id_marcacao IS NULL THEN 0 ELSE 1 END AS exportado
            FROM marcacoes m JOIN livros l ON l.id_livro = m.id_livro
            LEFT JOIN classificacoes c ON c.id_livro = m.id_livro AND c.id_marcacao = m.id_marcacao
            LEFT JOIN classificacao_temas t ON t.id_livro = c.id_livro AND t.id_marcacao = c.id_marcacao
            LEFT JOIN exportacoes_obsidian e ON e.id_livro = m.id_livro AND e.id_marcacao = m.id_marcacao
            WHERE m.tipo = 'kindle.highlight' AND m.data_exclusao IS NULL
                  AND trim(coalesce(m.texto, '')) <> ''
            ORDER BY m.id_livro, m.posicao_inicial IS NULL, m.posicao_inicial, m.rowid, t.ordem
            """;
        Map<Chave, Destaque> mapa = new LinkedHashMap<>();
        try (Connection con = banco.conectar(); PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Chave chave = new Chave(rs.getString("id_livro"), rs.getString("id_marcacao"));
                Destaque d = mapa.get(chave);
                if (d == null) { d = new Destaque(rs); mapa.put(chave, d); }
                String tema = rs.getString("tema");
                if (tema != null) d.temas.add(tema);
            }
        }
        for (Destaque d : mapa.values()) {
            if (d.atual() && (d.classificavel == 1) != !d.temas.isEmpty())
                throw new IOException("Classificacao incoerente: " + d.nome());
        }
        return List.copyOf(mapa.values());
    }

    public void exportar(Path vault, BancoDados banco, boolean aplicar) throws IOException, SQLException {
        vault = vault.toAbsolutePath().normalize();
        if (!Files.isDirectory(vault)) throw new IOException("Cofre nao encontrado: " + vault);
        List<Destaque> destaques = ler(banco);
        TaxonomiaTematica taxonomia = TaxonomiaTematica.carregar(
                Path.of("config", "taxonomia.json")
        );
        Map<String, List<Destaque>> livros = new LinkedHashMap<>();
        for (Destaque d : destaques) livros.computeIfAbsent(d.chave.livro(), k -> new ArrayList<>()).add(d);
        Map<String, Path> livrosExistentes = indexar(vault.resolve("Livros"), "flowbridge-asin");
        Map<String, Path> temasExistentes = indexar(vault.resolve("Temas"), "flowbridge-tema");
        Map<String, Path> marcacoesExistentes = indexar(vault.resolve("Marcacoes"), "flowbridge-destaque");
        Map<Path, Alteracao> plano = new LinkedHashMap<>();
        Map<String, Map<String, List<Destaque>>> temas = new TreeMap<>();
        Map<String, String> linksLivros = new HashMap<>();
        NormalizadorMetadados normalizador = new NormalizadorMetadados();
        for (var entrada : livros.entrySet()) {
            String id = entrada.getKey(); List<Destaque> lista = entrada.getValue(); Destaque primeiro = lista.getFirst();
            Path arquivo = livrosExistentes.get(id);
            if (arquivo == null) {
                if (lista.stream().anyMatch(d -> d.exportado)) throw new IOException("Nota antiga ausente: " + primeiro.livro);
                arquivo = vault.resolve("Livros").resolve(seguro(normalizador.normalizarTitulo(primeiro.livro, primeiro.autor)) + ".md");
            }
            String linkLivro = caminhoWiki(vault, arquivo);
            linksLivros.put(id, linkLivro);
            String atual = lerSeExiste(arquivo);
            String identidade = "<!-- flowbridge-asin: " + id + " -->";
            if (atual != null && !atual.startsWith(identidade + "\n") && !atual.startsWith(identidade + "\r\n"))
                throw new IOException("Nota existente nao pertence ao livro: " + arquivo);
            if (atual != null) {
                Bloco antigo = bloco(atual, arquivo);
                List<Destaque> ordemAnterior;
                if (normalizar(antigo.corpo()).startsWith("\n" + PREFIXO_HASH)) {
                    String conteudo = validarHash(antigo, arquivo);
                    ordemAnterior = ordemEmbeds(conteudo, lista);
                } else {
                    ordemAnterior = ordemLegada(antigo.corpo(), lista, arquivo);
                }
                if (primeiro.origem.equals("EBOK")) lista = ordemAnterior;
            }
            Map<String, Long> contagem = new HashMap<>();
            for (Destaque d : lista) for (String tema : d.temasAtivos()) {
                if (!tema.equals(SEM_TEMA) && !tema.equals(PENDENTE)) contagem.merge(tema, 1L, Long::sum);
                temas.computeIfAbsent(tema, k -> new LinkedHashMap<>()).computeIfAbsent(id, k -> new ArrayList<>()).add(d);
            }
            StringBuilder corpo = new StringBuilder();
            if (!contagem.isEmpty()) {
                List<String> ordenados = contagem.keySet().stream().sorted(Comparator.<String>comparingLong(contagem::get).reversed().thenComparing(String::compareToIgnoreCase)).toList();
                corpo.append("**Temas:** ").append(String.join(" · ", ordenados.stream().map(t -> "[[Temas/" + seguro(t) + "]]").toList())).append("\n\n");
            }
            for (Destaque d : lista) corpo.append(embed(d));
            String cabecalho = identidade + "\n\n**Autor:** " + normalizador.normalizarAutor(primeiro.autor) + "\n\n## Destaques\n\n";
            adicionar(plano, arquivo, atual, novoConteudo(atual, cabecalho, corpo.toString(), "\n", false, arquivo));
            for (Destaque d : lista) {
                String marcador = "<!-- flowbridge-destaque: " + d.nome() + " -->";
                // O nome interno e estavel, igual ao utilizado pelas referencias.
                Path caminho = vault.resolve("Marcacoes").resolve(d.nome() + ".md");
                Path anterior = marcacoesExistentes.get(d.nome());
                if (anterior != null && !anterior.equals(caminho)) throw new IOException("Destaque movido; corrija o caminho: " + anterior);
                String notas = lerSeExiste(caminho);
                verificarIdentidade(caminho, notas, marcador);
                StringBuilder nota = new StringBuilder("# ").append(d.tituloAtivo()).append("\n\n**Livro:** [[").append(linkLivro).append("]]\n\n**Temas:** ");
                nota.append(String.join(" · ", d.temasAtivos().stream().map(t -> "[[Temas/" + seguro(t) + "]]").toList())).append("\n\n");
                for (String linha : normalizar(d.texto).split("\n", -1)) nota.append("> ").append(linha).append("\n");
                nota.append("\n^trecho\n\n");
                adicionar(plano, caminho, notas, novoConteudo(notas, marcador + "\n\n", nota.toString(), "\n\n## Minhas reflexões\n", true, caminho));
            }
        }
        // Livros que ficaram sem destaques: esvazia apenas a regiao gerenciada da V1.
        for (var e : livrosExistentes.entrySet()) if (!livros.containsKey(e.getKey())) {
            String atual = Files.readString(e.getValue()); Bloco b = bloco(atual, e.getValue());
            if (!normalizar(b.corpo()).startsWith("\n" + PREFIXO_HASH)) {
                if (!normalizar(b.corpo()).isBlank()) throw new IOException("Revise nota legada sem destaques ativos: " + e.getValue());
            } else validarHash(b, e.getValue());
            adicionar(plano, e.getValue(), atual, novoConteudo(atual, "", "Nenhum destaque ativo.\n\n", "", false, e.getValue()));
        }
        // Temas que perderam todos os destaques continuam com as reflexoes pessoais.
        for (String t : temasExistentes.keySet()) temas.putIfAbsent(t, new LinkedHashMap<>());
        for (String tema : taxonomia.definicoes().keySet()) {
            temas.putIfAbsent(tema, new LinkedHashMap<>());
        }
        for (var e : temas.entrySet()) {
            String tema = e.getKey(); String identidade = "<!-- flowbridge-tema: " + tema + " -->";
            Path arquivo = vault.resolve("Temas").resolve(seguro(tema) + ".md");
            Path anterior = temasExistentes.get(tema);
            if (anterior != null && !anterior.equals(arquivo)) throw new IOException("Tema movido; corrija o caminho: " + anterior);
            String atual = lerSeExiste(arquivo); verificarIdentidade(arquivo, atual, identidade);
            int qtd = e.getValue().values().stream().mapToInt(List::size).sum();
            StringBuilder corpo = new StringBuilder("**" + qtd + " destaques**\n\n");
            taxonomia.buscarMacrotema(tema).ifPresent(macrotema ->
                    corpo.append("**Macrotema:** [[Macrotemas/")
                            .append(seguro(macrotema.nome()))
                            .append("]]\n\n")
            );
            for (var grupo : e.getValue().entrySet()) {
                String destino = linksLivros.get(grupo.getKey());
                boolean fila = tema.equals(SEM_TEMA) || tema.equals(PENDENTE);
                corpo.append("## ").append(fila ? destino.substring(destino.lastIndexOf('/') + 1) : "[[" + destino + "]]").append("\n\n");
                for (Destaque d : grupo.getValue()) corpo.append(embed(d));
            }
            adicionar(plano, arquivo, atual, novoConteudo(atual, identidade + "\n\n", corpo.toString(), "\n\n## Minhas reflexões\n", true, arquivo));
        }
        planejarMacrotemas(vault, taxonomia, plano);
        System.out.printf("Livros ativos: %d | Destaques ativos: %d | Notas tematicas: %d%n", livros.size(), destaques.size(), temas.size());
        System.out.printf("Classificacoes pendentes: %d | Arquivos novos: %d | Arquivos atualizados: %d%n", destaques.stream().filter(d -> !d.atual()).count(), plano.values().stream().filter(a -> a.antes() == null).count(), plano.values().stream().filter(a -> a.antes() != null).count());
        if (!aplicar) { System.out.println("Simulacao: nenhuma nota alterada."); return; }
        if (!plano.isEmpty()) aplicarPlano(vault, plano);
        // Registro idempotente. A V1 nunca usa o ledger para decidir quais destaques estao ativos.
        for (var e : livros.entrySet()) banco.registrarExportacoes(e.getKey(), e.getValue().stream().map(d -> d.chave.marcacao()).toList());
        System.out.println("Exportacao V1 concluida.");
    }
    private void planejarMacrotemas(
            Path vault,
            TaxonomiaTematica taxonomia,
            Map<Path, Alteracao> plano
    ) throws IOException {

        Path pasta = vault.resolve("Macrotemas");

        StringBuilder indice = new StringBuilder();

        indice.append("## Áreas do conhecimento\n\n");

        Map<String, Path> existentes =
                indexar(pasta, "flowbridge-macrotema");

        for (TaxonomiaTematica.Macrotema macrotema
                : taxonomia.macrotemas()) {

            String nomeSeguro = seguro(macrotema.nome());

            Path arquivo = pasta.resolve(nomeSeguro + ".md");

            Path anterior = existentes.get(macrotema.id());

            if (anterior != null && !anterior.equals(arquivo)) {
                throw new IOException(
                        "Macrotema movido: " + anterior
                );
            }

            String identidade =
                    "<!-- flowbridge-macrotema: "
                            + macrotema.id() + " -->";

            String atual = lerSeExiste(arquivo);

            verificarIdentidade(arquivo, atual, identidade);

            StringBuilder corpo = new StringBuilder();

            corpo.append("## Temas relacionados\n\n");

            for (String tema : macrotema.temas()) {

                corpo.append("- [[Temas/")
                        .append(seguro(tema))
                        .append("]]\n");
            }

            adicionar(
                    plano,
                    arquivo,
                    atual,
                    novoConteudo(
                            atual,
                            identidade + "\n\n",
                            corpo.toString(),
                            "\n\n## Minhas reflexoes\n",
                            true,
                            arquivo
                    )
            );

            indice.append("- [[Macrotemas/")
                    .append(nomeSeguro)
                    .append("]]\n");
        }

        Path arquivoIndice =
                pasta.resolve("Mapa do conhecimento.md");

        String identidadeIndice =
                "<!-- flowbridge-mapa: conhecimento -->";

        String atualIndice = lerSeExiste(arquivoIndice);

        verificarIdentidade(
                arquivoIndice, atualIndice, identidadeIndice
        );

        adicionar(
                plano,
                arquivoIndice,
                atualIndice,
                novoConteudo(
                        atualIndice,
                        identidadeIndice + "\n\n",
                        indice.toString(),
                        "\n",
                        true,
                        arquivoIndice
                )
        );
    }

    private static List<Destaque> ordemLegada(String corpo, List<Destaque> lista, Path arquivo) throws IOException {
        String s = normalizar(corpo);
        if (!s.startsWith("\n\n")) throw new IOException("Bloco antigo invalido: " + arquivo);
        s = s.substring(2);
        List<Destaque> faltam = new ArrayList<>(lista.stream().filter(d -> d.exportado).toList());
        faltam.sort(Comparator.comparingInt((Destaque d) -> d.texto.length()).reversed());
        List<Destaque> ordem = new ArrayList<>();
        while (!faltam.isEmpty()) {
            int achou = -1;
            for (int i = 0; i < faltam.size(); i++) if (s.startsWith(quoteLegada(faltam.get(i)))) { achou = i; break; }
            if (achou < 0) throw new IOException("Destaques antigos editados ou divergentes em " + arquivo);
            Destaque d = faltam.remove(achou); s = s.substring(quoteLegada(d).length()); ordem.add(d);
        }
        if (!s.isEmpty()) throw new IOException("Conteudo adicional no bloco antigo: " + arquivo);
        ordem.addAll(lista.stream().filter(d -> !d.exportado).toList());
        return ordem;
    }

    private static List<Destaque> ordemEmbeds(String corpo, List<Destaque> lista) {
        Map<String, Destaque> porNome = new LinkedHashMap<>(); for (Destaque d : lista) porNome.put(d.nome(), d);
        List<Destaque> ordem = new ArrayList<>(); Matcher m = EMBED.matcher(corpo);
        while (m.find()) { Destaque d = porNome.remove(m.group(1)); if (d != null) ordem.add(d); }
        ordem.addAll(porNome.values()); return ordem;
    }

    private static String quoteLegada(Destaque d) { return "> " + normalizar(d.texto) + "\n\n"; }
    private static String embed(Destaque d) { return "![[Marcacoes/" + d.nome() + "#^trecho]]\n\n"; }
    private static String normalizar(String texto) { return texto.replace("\r\n", "\n").replace("\r", "\n"); }
    private static String seguro(String s) { return s.replaceAll("[\\\\/:*?\"<>|#\\[\\]\\^]", "_").strip().replaceAll("\\.+$", ""); }
    private static String caminhoWiki(Path vault, Path arquivo) { return vault.relativize(arquivo).toString().replace('\\', '/').replaceFirst("\\.md$", ""); }
    private static String sha(String s) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private static String lerSeExiste(Path p) throws IOException { return Files.exists(p) ? Files.readString(p) : null; }
    private static void verificarIdentidade(Path p, String atual, String marcador) throws IOException {
        if (atual != null && !normalizar(atual).startsWith(marcador + "\n")) throw new IOException("Nao sobrescrevera nota pessoal: " + p);
    }
    private static Map<String, Path> indexar(Path pasta, String tipo) throws IOException {
        Map<String, Path> resultado = new LinkedHashMap<>(); if (!Files.isDirectory(pasta)) return resultado;
        String prefixo = "<!-- " + tipo + ": ";
        try (var arquivos = Files.walk(pasta)) {
            for (Path p : arquivos.filter(Files::isRegularFile).filter(f -> f.toString().endsWith(".md")).sorted().toList()) {
                try (var r = Files.newBufferedReader(p)) {
                    String linha = r.readLine();
                    if (linha != null && linha.startsWith(prefixo) && linha.endsWith(" -->")) {
                        String id = linha.substring(prefixo.length(), linha.length() - 4);
                        if (resultado.putIfAbsent(id, p) != null) throw new IOException("Identificador de nota duplicado: " + id);
                    }
                }
            }
        }
        return resultado;
    }
    private static Bloco bloco(String atual, Path arquivo) throws IOException {
        int i = atual.indexOf(INICIO), f = atual.indexOf(FIM);
        if (i < 0 || f < i || atual.indexOf(INICIO, i + INICIO.length()) >= 0 || atual.indexOf(FIM, f + FIM.length()) >= 0)
            throw new IOException("Marcadores de secao invalidos: " + arquivo);
        return new Bloco(i, f, atual.substring(i + INICIO.length(), f));
    }
    private static String validarHash(Bloco b, Path arquivo) throws IOException {
        String s = normalizar(b.corpo()); Matcher m = HASH.matcher(s);
        if (!m.find() || !sha(s.substring(m.end())).equals(m.group(1))) throw new IOException("Regiao gerenciada alterada manualmente: " + arquivo);
        return s.substring(m.end());
    }
    private static String novoConteudo(String atual, String prefixo, String corpo, String sufixo, boolean exigirV1, Path arquivo) throws IOException {
        String dados = "\n" + normalizar(corpo);
        String novo = INICIO + "\n" + PREFIXO_HASH + sha(dados) + " -->\n" + dados + FIM;
        if (atual == null) return prefixo + novo + sufixo;
        Bloco b = bloco(atual, arquivo);
        if (exigirV1 || normalizar(b.corpo()).startsWith("\n" + PREFIXO_HASH)) validarHash(b, arquivo);
        return atual.substring(0, b.inicio()) + novo + atual.substring(b.fim() + FIM.length());
    }
    private static void adicionar(Map<Path, Alteracao> plano, Path arquivo, String antes, String depois) throws IOException {
        if (Objects.equals(antes, depois)) return;
        if (plano.putIfAbsent(arquivo, new Alteracao(arquivo, antes, depois)) != null) throw new IOException("Colisao de caminhos: " + arquivo);
    }
    private static void escreverAtomico(Path p, String texto) throws IOException {
        Files.createDirectories(p.getParent()); Path temp = Files.createTempFile(p.getParent(), "flowbridge-", ".tmp");
        try { Files.writeString(temp, texto); Files.move(temp, p, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
        finally { Files.deleteIfExists(temp); }
    }
    private static void aplicarPlano(Path vault, Map<Path, Alteracao> plano) throws IOException {
        Path backup = Path.of("dados", "backups-obsidian-v1", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS"))).toAbsolutePath();
        Files.createDirectories(backup);
        for (Alteracao a : plano.values()) {
            if (!a.arquivo().normalize().startsWith(vault) || !Objects.equals(lerSeExiste(a.arquivo()), a.antes())) throw new IOException("Nota mudou durante simulacao: " + a.arquivo());
            if (a.antes() != null) { Path p = backup.resolve(vault.relativize(a.arquivo())); Files.createDirectories(p.getParent()); Files.copy(a.arquivo(), p); }
        }
        List<Alteracao> escritos = new ArrayList<>();
        try {
            for (Alteracao a : plano.values()) {
                if (!Objects.equals(lerSeExiste(a.arquivo()), a.antes())) throw new IOException("Nota mudou durante exportacao: " + a.arquivo());
                escreverAtomico(a.arquivo(), a.depois()); escritos.add(a);
            }
        } catch (IOException e) {
            for (Alteracao a : escritos) try {
                if (Objects.equals(lerSeExiste(a.arquivo()), a.depois())) {
                    if (a.antes() == null) Files.deleteIfExists(a.arquivo()); else escreverAtomico(a.arquivo(), a.antes());
                }
            } catch (IOException rollback) { e.addSuppressed(rollback); }
            throw e;
        }
        System.out.println("Backup das notas antigas: " + backup);
    }
}
