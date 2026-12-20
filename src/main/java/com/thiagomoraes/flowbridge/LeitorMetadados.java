package com.thiagomoraes.flowbridge;

import org.w3c.dom.Element;
import org.xml.sax.SAXException;

import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.nio.file.Path;


import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

public class LeitorMetadados {

    public List<Livro> lerLivros(Path arquivo)
            throws IOException, ParserConfigurationException, SAXException{

            DocumentBuilderFactory fabrica = DocumentBuilderFactory.newInstance();
            DocumentBuilder leitor = fabrica.newDocumentBuilder();
            Document documento = leitor.parse(arquivo.toFile());

            NodeList registrosXml = documento.getElementsByTagName("meta_data");

            List<Livro> livros = new ArrayList<>();

            for (int i = 0; i < registrosXml.getLength(); i++) {
                Element livro= (Element) registrosXml.item(i);
                String titulo = extrairInformacoes(livro,"title");
                String autor = extrairInformacoes(livro,"author");
                String asin = extrairInformacoes(livro,"ASIN");
                String tipoDeConteudo= extrairInformacoes(livro,"cde_contenttype");

                if("PDOC".equals(tipoDeConteudo)) {
                    Livro livroAtual = new Livro(titulo, autor, asin);
                    livros.add(livroAtual);
                }

                }
        return livros;
    }
    private static String extrairInformacoes(Element elementoXml, String tag) {
        return elementoXml.getElementsByTagName(tag).item(0).getTextContent();

    }
}
