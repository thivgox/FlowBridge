package com.thiagomoraes.readwisethi;



public class Marcacao {
  private String idMarcacao;
  private String tipo;
  private Long posicaoInicial;
  private Long posicaoFinal;
  private String dataCriacao;
  private String texto;

  public Marcacao(String idMarcacao, String tipo, Long posicaoInicial, Long posicaoFinal, String dataCriacao, String texto) {
      this.setIdMarcacao(idMarcacao);
      this.setTipo(tipo);
      this.setPosicaoInicial(posicaoInicial);
      this.setPosicaoFinal(posicaoFinal);
      this.setDataCriacao(dataCriacao);
      this.setTexto(texto);

  }




    public String getIdMarcacao() {
        return idMarcacao;
    }

    public void setIdMarcacao(String idMarcacao) {
        this.idMarcacao = idMarcacao;
    }

    public String getTipo() {
        return tipo;
    }

    public void setTipo(String tipo) {
        this.tipo = tipo;
    }

    public Long getPosicaoInicial() {
        return posicaoInicial;
    }

    public void setPosicaoInicial(Long posicaoInicial) {
        this.posicaoInicial = posicaoInicial;
    }

    public Long getPosicaoFinal() {
        return posicaoFinal;
    }

    public void setPosicaoFinal(Long posicaoFinal) {
        this.posicaoFinal = posicaoFinal;
    }

    public String getDataCriacao() {
        return dataCriacao;
    }

    public void setDataCriacao(String dataCriacao) {
        this.dataCriacao = dataCriacao;
    }

    public String getTexto() {
        return texto;
    }

    public void setTexto(String texto) {
        this.texto = texto;
    }
}

