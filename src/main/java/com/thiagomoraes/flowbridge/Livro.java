package com.thiagomoraes.flowbridge;
import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;

public class Livro  {
    private  String titulo;
    private  String autor;
    private  String idLivro;
    private Long ultimaPosicaoLeitura;
    private Long posicaoInicialLivro;
    private Long posicaoFinalLivro;
    private List<Marcacao> marcacoes = new ArrayList<>();



    public Livro(String titulo, String autor, String idLivro) {
        this.setTitulo(titulo);
        this.setAutor(autor);
        this.setIdLivro(idLivro);



    }


    @Override
    public String toString() {
        return this.titulo;
    }
    public String getTitulo() {
        return titulo;
    }

    private int contarMarcacoesPorTipo(String tipo) {
        int quantidade= 0;
        for (Marcacao marcacao : marcacoes) {
            if (tipo.equals(marcacao.getTipo())) {
                quantidade++;
            }
        }
        return quantidade;
    }
    public  int getQuantidadeHighlights(){
        return contarMarcacoesPorTipo("kindle.highlight");
    }
    public int getQuantidadeBookmarks(){
        return contarMarcacoesPorTipo("kindle.bookmark");
    }

    public void setTitulo(String titulo) {
        if(titulo== null || titulo.isBlank()){
            System.out.println("titulo invalido");
        }
        else{
            this.titulo = titulo;
        }
    }

    public void adicionarMarcacao(Marcacao marcacao){
        this.marcacoes.add(marcacao);
    }
    public int getQuantidadeMarcacao(){
        return this.marcacoes.size();
    }

    public String getAutor() {
        return autor;
    }

    public void setAutor(String autor) {
        if (autor == null || autor.isBlank()) {
            System.out.println("autor invalido");
        } else {
            this.autor = autor;
        }
    }
    public Long getPosicaoInicialLivro() {
        return posicaoInicialLivro;
    }

    public void setPosicaoInicialLivro(Long posicaoInicialLivro) {
        this.posicaoInicialLivro = posicaoInicialLivro;
    }

    public Long getUltimaPosicaoLeitura() {
        return ultimaPosicaoLeitura;
    }

    public void setUltimaPosicaoLeitura(Long ultimaPosicaoLeitura) {
        this.ultimaPosicaoLeitura = ultimaPosicaoLeitura;
    }
    public Long getPosicaoFinalLivro() {
        return posicaoFinalLivro;
    }

    public void setPosicaoFinalLivro(Long posicaoFinalLivro) {
        this.posicaoFinalLivro = posicaoFinalLivro;
    }

    public String getIdLivro() {
        return idLivro;
    }

    public void setIdLivro(String idLivro) {
        this.idLivro = idLivro;
    }
    public List<Marcacao> getMarcacoes() {
        return List.copyOf(this.marcacoes);
    }
    public List<Marcacao> getMarcacoesOrdenadas() {
        List<Marcacao> ordenadas = new ArrayList<>(this.marcacoes);

        ordenadas.sort(Comparator.comparing(Marcacao::getPosicaoInicial,
                Comparator.nullsLast(Comparator.naturalOrder())));

        return ordenadas;
    }
}
