import argparse
import os
import re
import sqlite3
import tempfile
import unicodedata
from collections import defaultdict
from datetime import datetime
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
INICIO = "<!-- flowbridge-inicio -->"
FIM = "<!-- flowbridge-fim -->"


def palavra_unica(texto):
    texto = unicodedata.normalize("NFC", (texto or "").strip())
    while texto and (unicodedata.category(texto[0])[0] in "PS" or texto[0].isspace()):
        texto = texto[1:]
    while texto and (unicodedata.category(texto[-1])[0] in "PS" or texto[-1].isspace()):
        texto = texto[:-1]
    return bool(re.fullmatch(r"[^\W\d_]+(?:[-\u2010\u2011\x27\u2019][^\W\d_]+)*", texto))


def normalizar(texto):
    return texto.replace("\r\n", "\n").replace("\r", "\n")


def escrever_atomico(arquivo, dados):
    with tempfile.NamedTemporaryFile(dir=arquivo.parent, delete=False) as temp:
        caminho = Path(temp.name)
        temp.write(dados)
    try:
        os.replace(caminho, arquivo)
    finally:
        caminho.unlink(missing_ok=True)


def preparar_notas(con, vault, por_livro):
    pasta = vault / "Livros"
    if not pasta.is_dir():
        raise RuntimeError("Pasta Livros nao encontrada")
    notas = defaultdict(list)
    for arquivo in pasta.rglob("*.md"):
        original = arquivo.read_bytes()
        texto = original.decode("utf-8")
        match = re.match(r"^\ufeff?<!-- flowbridge-asin: (.+?) -->", texto)
        if match and match[1] in por_livro:
            notas[match[1]].append((arquivo, original, texto))
    alteracoes = {}
    for id_livro, ids in por_livro.items():
        registros = con.execute("""
            SELECT m.id_marcacao, m.texto
            FROM marcacoes m
            JOIN exportacoes_obsidian e
              ON m.id_livro=e.id_livro AND m.id_marcacao=e.id_marcacao
            WHERE m.id_livro=? AND m.data_exclusao IS NULL
        """, (id_livro,)).fetchall()
        if not any(r["id_marcacao"] in ids for r in registros):
            continue
        if len(notas[id_livro]) != 1:
            raise RuntimeError(f"Nota ausente ou duplicada: {id_livro}")
        arquivo, original, texto = notas[id_livro][0]
        if texto.count(INICIO) != 1 or texto.count(FIM) != 1:
            raise RuntimeError(f"Estrutura invalida: {arquivo.name}")
        inicio = texto.index(INICIO) + len(INICIO)
        fim = texto.index(FIM)
        corpo = normalizar(texto[inicio:fim])
        if fim < inicio or not corpo.startswith("\n\n"):
            raise RuntimeError(f"Estrutura invalida: {arquivo.name}")
        blocos = [("> " + normalizar(r["texto"]) + "\n\n", r["id_marcacao"] in ids) for r in registros]
        blocos.sort(key=lambda b: len(b[0]), reverse=True)
        restante = corpo[2:]
        manter = []
        while blocos:
            i = next((i for i, b in enumerate(blocos) if restante.startswith(b[0])), None)
            if i is None:
                raise RuntimeError(f"Conteudo editado: {arquivo.name}")
            bloco, excluir = blocos.pop(i)
            restante = restante[len(bloco):]
            if not excluir:
                manter.append(bloco)
        if restante:
            raise RuntimeError(f"Conteudo extra: {arquivo.name}")
        novo = texto[:inicio] + "\n\n" + "".join(manter) + texto[fim:]
        alteracoes[arquivo] = (original, novo.encode("utf-8"))
    return alteracoes


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--aplicar", action="store_true")
    parser.add_argument("--esperado", type=int)
    parser.add_argument("--vault", type=Path, default=Path.home() / "OneDrive" / "Documentos" / "Obsidian Vault")
    args = parser.parse_args()
    banco = RAIZ / "dados" / "flowbridge.db"
    modo = "rw" if args.aplicar else "ro"
    con = sqlite3.connect(banco.resolve().as_uri() + "?mode=" + modo, uri=True)
    con.row_factory = sqlite3.Row
    try:
        por_livro = defaultdict(set)
        for r in con.execute("SELECT id_livro,id_marcacao,texto FROM marcacoes WHERE tipo='kindle.highlight' AND data_exclusao IS NULL"):
            if palavra_unica(r["texto"]):
                por_livro[r["id_livro"]].add(r["id_marcacao"])
        quantidade = sum(map(len, por_livro.values()))
        print(f"Palavras isoladas: {quantidade}; livros: {len(por_livro)}")
        if quantidade == 0:
            return
        alteracoes = preparar_notas(con, args.vault, por_livro)
        print(f"Notas validadas: {len(alteracoes)}")
        if not args.aplicar:
            print("Simulacao: nada foi alterado.")
            return
        if args.esperado != quantidade:
            raise RuntimeError("Quantidade diferente da confirmada; execute a simulacao primeiro")
        agora = datetime.now().strftime("%Y%m%d_%H%M%S_%f")
        backup = RAIZ / "dados" / "backups-limpeza" / agora
        backup.mkdir(parents=True)
        with sqlite3.connect(backup / "flowbridge.db") as destino:
            con.backup(destino)
        for arquivo, (original, _) in alteracoes.items():
            copia = backup / arquivo.relative_to(args.vault)
            copia.parent.mkdir(parents=True, exist_ok=True)
            copia.write_bytes(original)
        escritos = []
        con.execute("BEGIN IMMEDIATE")
        try:
            for arquivo, (original, novo) in alteracoes.items():
                if arquivo.read_bytes() != original:
                    raise RuntimeError(f"Nota mudou durante a operacao: {arquivo.name}")
            for id_livro, ids in por_livro.items():
                for id_marcacao in ids:
                    c = con.execute("UPDATE marcacoes SET data_exclusao=CURRENT_TIMESTAMP WHERE id_livro=? AND id_marcacao=? AND data_exclusao IS NULL", (id_livro, id_marcacao))
                    if c.rowcount != 1:
                        raise RuntimeError("Banco mudou durante a operacao")
            for arquivo, (original, novo) in alteracoes.items():
                escrever_atomico(arquivo, novo)
                escritos.append(arquivo)
            con.commit()
        except BaseException:
            con.rollback()
            for arquivo in escritos:
                escrever_atomico(arquivo, alteracoes[arquivo][0])
            raise
        print(f"Exclusao logica concluida: {quantidade}")
        print(f"Backup: {backup}")
    finally:
        con.close()


if __name__ == "__main__":
    main()
