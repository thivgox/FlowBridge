import json
from pathlib import Path
from tempfile import TemporaryDirectory
from shutil import copyfile
from vendor.kfxlib import YJ_Book

def converter_livro(arquivo: Path) -> dict:
    with TemporaryDirectory() as pasta:
        arquivo_kfx = Path(pasta) / "livro.kfx"
        copyfile(arquivo, arquivo_kfx)

        livro = YJ_Book(str(arquivo_kfx))
        resultado = livro.convert_to_json_content()

        return json.loads(resultado)

def extrair_texto(dados: dict, posicao_inicial: int, posicao_final: int) -> str:
    partes = []

    for bloco in dados["data"]:
        if bloco["type"] != 1:
            continue
        texto = bloco["content"]
        inicio_bloco = bloco["position"]
        fim_bloco = inicio_bloco + len(texto)

        inicio = max(posicao_inicial, inicio_bloco)
        fim = min(posicao_final + 1, fim_bloco)

        if inicio < fim:
            trecho = texto[inicio - inicio_bloco:fim - inicio_bloco]
            partes.append(trecho)

    return "".join(partes)
def localizar_arquivo (id_livro: str) -> Path:
    nome_pasta = id_livro + "_PDOC"
    return (
        Path.home()
        / "AppData"
        / "Local"
        / "Packages"
        / "AMZNKindle.AmazonKindleReadingApp_m1sc522ngdk36"
        / "LocalState"
        / "Classic"
        / "Content"
        / nome_pasta
        / (nome_pasta + ".azw")
    )