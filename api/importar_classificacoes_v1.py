"""Importa a referencia da V1 no SQLite, com simulacao como padrao.

Uso no repositorio FlowBridge:
  python api/importar_classificacoes_v1.py
  python api/importar_classificacoes_v1.py --aplicar
"""
import argparse
import hashlib
import json
import re
import sqlite3
from datetime import datetime
from pathlib import Path


DDL_CLASSIFICACOES = """
CREATE TABLE IF NOT EXISTS classificacoes (
    id_livro TEXT NOT NULL,
    id_marcacao TEXT NOT NULL,
    classificavel INTEGER NOT NULL CHECK (classificavel IN (0, 1)),
    titulo TEXT NOT NULL,
    texto_sha256 TEXT NOT NULL CHECK (length(texto_sha256) = 64),
    fonte TEXT NOT NULL,
    versao TEXT NOT NULL,
    rotulos_revisados INTEGER NOT NULL DEFAULT 0 CHECK (rotulos_revisados IN (0, 1)),
    observacao TEXT NOT NULL DEFAULT '',
    data_classificacao TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id_livro, id_marcacao),
    FOREIGN KEY (id_livro, id_marcacao)
        REFERENCES marcacoes(id_livro, id_marcacao) ON DELETE CASCADE,
    CHECK ((classificavel = 1 AND length(trim(titulo)) BETWEEN 1 AND 80)
        OR (classificavel = 0 AND titulo = ''))
)
"""

DDL_TEMAS = """
CREATE TABLE IF NOT EXISTS classificacao_temas (
    id_livro TEXT NOT NULL,
    id_marcacao TEXT NOT NULL,
    tema TEXT NOT NULL CHECK (length(trim(tema)) > 0),
    ordem INTEGER NOT NULL CHECK (ordem BETWEEN 1 AND 3),
    PRIMARY KEY (id_livro, id_marcacao, tema),
    UNIQUE (id_livro, id_marcacao, ordem),
    FOREIGN KEY (id_livro, id_marcacao)
        REFERENCES classificacoes(id_livro, id_marcacao) ON DELETE CASCADE
)
"""

DDL_INDICE = """
CREATE INDEX IF NOT EXISTS idx_classificacao_temas_tema
    ON classificacao_temas(tema)
"""


def ler_referencia(arquivo):
    dados = json.loads(arquivo.read_text(encoding="utf-8"))
    taxonomia = set(dados["taxonomia"])
    registros = {}
    for c in dados["classificacoes"]:
        chave = c["idLivro"], c["idMarcacao"]
        temas = c["temas"]
        classificavel = c["classificavel"]
        titulo = c["titulo"]
        if chave in registros:
            raise ValueError(f"Identificador duplicado: {chave}")
        if type(classificavel) is not bool or classificavel != bool(temas):
            raise ValueError(f"Classificacao incoerente: {chave}")
        if classificavel and (not titulo.strip() or len(titulo) > 80):
            raise ValueError(f"Titulo invalido: {chave}")
        if not classificavel and titulo != "":
            raise ValueError(f"Titulo de destaque sem classificacao: {chave}")
        if len(temas) > 3 or len(set(temas)) != len(temas) or not set(temas) <= taxonomia:
            raise ValueError(f"Temas invalidos: {chave}")
        if not re.fullmatch(r"[0-9a-f]{64}", c["textoSha256"]):
            raise ValueError(f"Hash invalido: {chave}")
        revisado = c.get("rotulosRevisados", False)
        if type(revisado) is not bool:
            raise ValueError(f"Indicador de revisao invalido: {chave}")
        metadados = (int(classificavel), titulo, c["textoSha256"], dados["fonte"],
                     dados["versao"], int(revisado), c.get("observacao", ""))
        registros[chave] = metadados, temas
    if len(registros) != dados["quantidade"]:
        raise ValueError("Quantidade de classificacoes divergente.")
    return registros


def conectar(banco, modo):
    con = sqlite3.connect(banco.resolve().as_uri() + "?mode=" + modo, uri=True, timeout=10)
    con.execute("PRAGMA foreign_keys = ON")
    return con


def validar_origem(con, registros):
    for chave, (metadados, _) in registros.items():
        r = con.execute("""
            SELECT texto FROM marcacoes
            WHERE id_livro = ? AND id_marcacao = ?
                AND tipo = 'kindle.highlight' AND data_exclusao IS NULL
        """, chave).fetchone()
        if r is None or r[0] is None:
            raise RuntimeError(f"Destaque ausente ou excluido: {chave}")
        if hashlib.sha256(r[0].encode("utf-8")).hexdigest() != metadados[2]:
            raise RuntimeError(f"Texto mudou desde a classificacao: {chave}")


def tabelas_existem(con):
    nomes = {r[0] for r in con.execute("""
        SELECT name FROM sqlite_master WHERE type = 'table'
        AND name IN ('classificacoes', 'classificacao_temas')
    """)}
    if len(nomes) == 1:
        raise RuntimeError("Schema parcial de classificacao. Revise antes de importar.")
    return len(nomes) == 2


def planejar(con, registros):
    validar_origem(con, registros)
    novos, iguais = [], 0
    existem = tabelas_existem(con)
    for chave, (metadados, temas) in registros.items():
        atual = con.execute("""
            SELECT classificavel, titulo, texto_sha256, fonte, versao,
                   rotulos_revisados, observacao
            FROM classificacoes WHERE id_livro = ? AND id_marcacao = ?
        """, chave).fetchone() if existem else None
        if atual is None:
            novos.append(chave)
            continue
        temas_atuais = [r[0] for r in con.execute("""
            SELECT tema FROM classificacao_temas WHERE id_livro = ? AND id_marcacao = ?
            ORDER BY ordem
        """, chave)]
        if tuple(atual) != metadados or temas_atuais != temas:
            raise RuntimeError(f"Classificacao existente diferente; nao sera sobrescrita: {chave}")
        iguais += 1
    return novos, iguais


def criar_backup(banco):
    pasta = banco.parent / "backups-classificacao" / datetime.now().strftime("%Y%m%d_%H%M%S_%f")
    pasta.mkdir(parents=True, exist_ok=False)
    copia = pasta / banco.name
    origem = conectar(banco, "ro")
    destino = sqlite3.connect(copia)
    try:
        origem.backup(destino)
        if destino.execute("PRAGMA quick_check").fetchone()[0] != "ok":
            raise RuntimeError("Backup nao passou na verificacao do SQLite.")
    finally:
        destino.close()
        origem.close()
    return copia


def importar(banco, registros, aplicar=False):
    # A simulacao abre o arquivo estritamente em modo somente leitura.
    con = conectar(banco, "ro")
    try:
        novos, iguais = planejar(con, registros)
    finally:
        con.close()
    print(f"Classificacoes verificadas: {len(registros)}")
    print(f"Novas: {len(novos)} | Ja registradas: {iguais}")
    print(f"Com temas: {sum(bool(temas) for _, temas in registros.values())}")
    print(f"Sem classificacao: {sum(not temas for _, temas in registros.values())}")
    print(f"Vinculos tematicos: {sum(len(temas) for _, temas in registros.values())}")
    if not aplicar:
        print("Simulacao concluida; nada foi modificado.")
        return
    if not novos:
        print("Nada novo para importar.")
        return
    backup = criar_backup(banco)
    con = conectar(banco, "rw")
    try:
        con.execute("BEGIN IMMEDIATE")
        # Verifica novamente sob bloqueio de escrita para impedir divergencias.
        novos_agora, _ = planejar(con, registros)
        if novos_agora != novos:
            raise RuntimeError("Banco mudou durante a importacao; execute novamente.")
        for ddl in (DDL_CLASSIFICACOES, DDL_TEMAS, DDL_INDICE):
            con.execute(ddl)
        for chave in novos:
            metadados, temas = registros[chave]
            con.execute("""
                INSERT INTO classificacoes (id_livro, id_marcacao, classificavel,
                    titulo, texto_sha256, fonte, versao, rotulos_revisados, observacao)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """, (*chave, *metadados))
            con.executemany("""
                INSERT INTO classificacao_temas (id_livro, id_marcacao, tema, ordem)
                VALUES (?, ?, ?, ?)
            """, [(*chave, tema, ordem) for ordem, tema in enumerate(temas, 1)])
        if con.execute("PRAGMA foreign_key_check").fetchall():
            raise RuntimeError("Falha de integridade referencial.")
        con.commit()
    except BaseException:
        con.rollback()
        raise
    finally:
        con.close()
    print(f"Importacao concluida: {len(novos)} novas classificacoes.")
    print(f"Backup: {backup}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--banco", type=Path, default=Path("dados/flowbridge.db"))
    parser.add_argument("--arquivo", type=Path, default=Path("dados/classificacoes/classificacoes_v1.json"))
    parser.add_argument("--aplicar", action="store_true")
    args = parser.parse_args()
    importar(args.banco, ler_referencia(args.arquivo), args.aplicar)


if __name__ == "__main__":
    main()
