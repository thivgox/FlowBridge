from fastapi import FastAPI
from pydantic import BaseModel
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field
from extrator_kfx import localizar_arquivo, converter_livro, extrair_texto
from pathlib import Path
from datetime import datetime
import json
app = FastAPI()
from classificador import (
    ClassificadorTematico,
    ResultadoClassificacao
)
classificador = ClassificadorTematico()

from urllib.error import HTTPError, URLError
from pydantic import ValidationError



class PedidoExtracao(BaseModel):
    idLivro: str = Field(pattern=r"^[A-Za-z0-9]+$")
    idMarcacao: str
    posicaoInicial: int
    posicaoFinal: int

@app.get("/health")
def verificar_status():
    return {"status": "ok"}




@app.post("/importar-biblioteca")
def importar_biblioteca(livros : list[dict]):

    pasta = Path(__file__).resolve().parent.parent
    pasta = pasta/ "dados"/"importacoes"

    pasta.mkdir(parents=True, exist_ok=True)

    horario = datetime.now().strftime("%Y%m%d_%H%M%S")
    nome = f"biblioteca_{horario}.json"
    arquivo = pasta / nome

    with arquivo.open("x", encoding="utf-8") as destino:
        json.dump(livros, destino, ensure_ascii=False,indent=2)
    return {
        "status": "salvo",
        "arquivo": nome,
        "quantidadeLivros": len(livros),

            }


@app.post("/extrair")
def extrair(pedido: PedidoExtracao):

    if pedido.posicaoInicial < 0 or pedido.posicaoFinal <= pedido.posicaoInicial:
        raise HTTPException(status_code=422, detail="Posições inválidas")

    arquivo = localizar_arquivo(pedido.idLivro)

    if not arquivo.is_file():
        raise HTTPException(status_code=404, detail = "livro não encontrado")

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

class MarcacaoExtracao(BaseModel):
    idMarcacao: str
    posicaoInicial: int
    posicaoFinal: int

class PedidoExtracaoLote(BaseModel):
    idLivro: str = Field(pattern=r"^[A-Za-z0-9]+$")
    marcacoes: list[MarcacaoExtracao]

@app.post("/extrair-lote")
def extrair(pedido: PedidoExtracaoLote):
    arquivo = localizar_arquivo(pedido.idLivro)

    if not arquivo.is_file():
        raise HTTPException(
        status_code=404,
        detail = "livro nao encontrado"
        )
    dados = converter_livro(arquivo)
    resultados = []
    for marcacao in pedido.marcacoes:
        if(
            marcacao.posicaoInicial < 0 or
            marcacao.posicaoFinal < marcacao.posicaoInicial
        ):
            resultados.append(
                {
                    "idMarcacao": marcacao.idMarcacao,
                    "status": "erro",
                    "motivo": "posicoes invalidas"
                })
            continue

        texto = extrair_texto(
            dados,
            marcacao.posicaoInicial,
            marcacao.posicaoFinal
        )
        resultados.append({
            "idMarcacao": marcacao.idMarcacao,
            "status": "extraido" if texto.strip() else "vazio",
            "texto": texto
        })
    return {
        "idLivro": pedido.idLivro,
        "quantidade" : len(resultados),
        "marcacoes" : resultados
    }
class PedidoClassificacao(BaseModel):

    texto: str
    tituloLivro: str = ""
    autor: str = ""


@app.post(
    "/classificar",
    response_model=ResultadoClassificacao
)
def classificar(pedido: PedidoClassificacao):

    try:

        return classificador.classificar(
            pedido.texto,
            pedido.tituloLivro,
            pedido.autor
        )

    except HTTPError:

        raise HTTPException(
            status_code=502,
            detail="Erro na resposta do Ollama"
        )

    except (URLError, TimeoutError):

        raise HTTPException(
            status_code=503,
            detail="Ollama indisponivel"
        )

    except (ValidationError, ValueError, KeyError):

        raise HTTPException(
            status_code=502,
            detail="Resposta invalida do modelo de IA"
        )

