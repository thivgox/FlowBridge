package com.thiagomoraes.flowbridge;

public class TesteApiPython {

    public static void main(String[] args)
            throws Exception {

        GerenciadorApiPython api =
                new GerenciadorApiPython();

        try {
            api.garantirDisponibilidade();
            api.garantirDisponibilidade();
        } finally {
            api.parar();
        }
    }
}