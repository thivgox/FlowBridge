package com.thiagomoraes.flowbridge;

import java.nio.file.Files;
import java.nio.file.Path;

public class ConfiguracaoFlowBridge {

    public Path localizarVault() {

        String caminho = System.getenv("FLOWBRIDGE_VAULT");

        if(caminho == null||caminho.isBlank()) {
            throw new IllegalStateException(
                    "caminho nao esta definida para cofre Vault"
            );
        }
        Path vault = Path.of(caminho);

        if(!Files.isDirectory(vault)) {
            throw new IllegalStateException(
                    "cofre n definido " + vault
            );
        }

        return vault;
    }
}