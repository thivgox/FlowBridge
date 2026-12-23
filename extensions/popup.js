async function  extrairLivros() {
    const biblioteca = document.querySelectorAll(
        ".kp-notebook-library-each-book"
    );

    const livros = [];

    async function aguardarLivro(idLivro, destaquesAnteriores) {
        for (let tentativa = 0; tentativa < 40; tentativa++) {
            const asinAtual = document.querySelector(
                "#kp-notebook-annotations-asin"
            )?.value;
            const destaquesSubstituidos = destaquesAnteriores.every(destaque => !destaque.isConnected);
            if (asinAtual == idLivro && destaquesSubstituidos) {
                return;
            }
            await new Promise(resolve => setTimeout(resolve, 250));

        }

        throw new Error("livro nao carrecado " + idLivro);
    }

        for (const livro of biblioteca) {
                 const livroAtual = {
                        idLivro: livro.id,
                        titulo: livro.querySelector("h2").textContent.trim(),
                        autor: livro.querySelector("p").textContent.trim(),
                        marcacoes:[]
        };
        const asinAtual = document.querySelector(
            "#kp-notebook-annotations-asin"
        )?.value;
        if (asinAtual !== livroAtual.idLivro){
            const destaquesAnteriores = Array.from(
                document.querySelectorAll('span[id="highlight"]')
            );
            livro.querySelector("a").click();
            await aguardarLivro(
                livroAtual.idLivro,
                destaquesAnteriores
            );
        }
        const destaques =document.querySelectorAll(
            'span[id="highlight"]'
        );
        for (const destaque of destaques){
            const marcacaoAtual = {

                    idMarcacao: destaque.closest('div[id^="highlight-"]')?.id ?? null,
                    tipo:"kindle.highlight",
                    texto: destaque.textContent.trim()
                };

                livroAtual.marcacoes.push(marcacaoAtual);
            }
            livros.push(livroAtual);

        }
    return livros;
}
async function exportarJson(livros) {
    const resposta = await fetch(
        "http://127.0.0.1:8000/importar-biblioteca",
        {
            method: "POST",
            headers: {
                "Content-Type": "application/json"
            },
            body: JSON.stringify(livros)
        }
    );
    if (!resposta.ok) {
        throw new Error("erro ao salvar a biblioteca")
    }
    return await resposta.json();
}

    document.getElementById("importar").addEventListener("click", async ()=> {
        const [aba] = await chrome.tabs.query({
            active: true,
            currentWindow: true
        });
        const resultado = await chrome.scripting.executeScript({
            target: {tabId: aba.id},
            func: extrairLivros
        });

        const livros = resultado[0].result;

        document.getElementById("status").textContent = "livros encontrados  " + livros.length;
             const resultadoImportacao = await  exportarJson(livros);
             document.getElementById("status").textContent="arquivo salvo" + resultadoImportacao.arquivo;

    });