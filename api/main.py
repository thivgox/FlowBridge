from fastapi import FastAPI
from pydantic import BaseModel
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field
from extrator_kfx import localizar_arquivo, converter_livro, extrair_texto
app = FastAPI()



class PedidoExtracao(BaseModel):
    idLivro: str = Field(pattern=r"^[A-Za-z0-9]+$")
    idMarcacao: str
    posicaoInicial: int
    posicaoFinal: int

@app.get("/health")
def verificar_status():
    return {"status": "ok"}

@app.post("/extrair")
def extrair(pedido: PedidoExtracao):

    if pedido.posicaoInicial < 0 or pedido.posicaoFinal <= pedido.posicaoInicial:
        raise HTTPException(status_code=422, detail="Posições inválidas")

    arquivo = localizar_arquivo(pedido.idLivro)

    if not arquivo.is_file():
        raise HTTPException(status_code=404, details = "livro não encontrado")

    dados = converter_livro(arquivo)

    texto = extrair_texto(
        dados,
        pedido.posicaoInicial,
        pedido.posicaoFinal
        )

    return{
        "status": "extraido",
        "idLivro": pedido.idLivro,
        "idMarcacao": pedido.idMarcacao,
        "texto": texto
    }


