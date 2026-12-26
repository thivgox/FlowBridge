 package com.thiagomoraes.flowbridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ConsolidadorBiblioteca {

    public List<Livro> consolidar(
            List<Livro> bibliotecaDesktop,
            List<Livro> bibliotecaWeb){
        Map<String, Livro> livrosPorId = new HashMap<>();

        for (Livro livro : bibliotecaDesktop){
            livrosPorId.put(livro.getIdLivro(), livro);

        }
        for (Livro livro : bibliotecaWeb){
            if (!livrosPorId.containsKey(livro.getIdLivro())){
                livrosPorId.put(livro.getIdLivro(), livro);
            }
        }
        return new ArrayList<>(livrosPorId.values());
    }


}
