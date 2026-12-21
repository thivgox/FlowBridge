function  extrairLivros(){
    const biblioteca = document.querySelectorAll()(
        ".kp-notebook-library-each-book"
    );

    const livros = [];

    for (const livro of biblioteca){
        const livroAtual = {
            idLivro:livro.id,
            titulo: livro.querySelector("h2").textContent.trim(),
            autor: livro.querySelector("p").textContent.trim()
        };
        livros.push(livroAtual);
    }
    return livros;
}