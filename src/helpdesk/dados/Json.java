package helpdesk.dados;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

class Json {
    private static final String TEXTO = "\"(?:[^\"\\\\\\p{Cntrl}]|\\\\(?:[\"\\\\/bfnrt]|u[0-9a-fA-F]{4}))*+\"";
    private static final Pattern CAMPO = Pattern.compile("(" + TEXTO + ")\\s*:\\s*(" + TEXTO + ")");
    private static final Pattern OBJETO = Pattern.compile("\\{\\s*(?:" + CAMPO.pattern() + "(?:\\s*,\\s*" + CAMPO.pattern() + ")*)?\\s*\\}");

    static List<Map<String, String>> ler(Path arquivo) throws IOException {
        String json = new String(Files.readAllBytes(arquivo), StandardCharsets.UTF_8).trim();
        if (!json.startsWith("[") || !json.endsWith("]")) throw new IOException("JSON inválido: " + arquivo);
        String resto = json.substring(1, json.length() - 1).trim();
        List<Map<String, String>> lista = new ArrayList<>();
        while (!resto.isEmpty()) {
            Matcher objeto = OBJETO.matcher(resto);
            if (!objeto.lookingAt()) throw new IOException("JSON inválido: " + arquivo);
            Map<String, String> valores = new LinkedHashMap<>();
            Matcher campo = CAMPO.matcher(objeto.group());
            while (campo.find()) valores.put(decodificar(campo.group(1)), decodificar(campo.group(2)));
            lista.add(valores);
            resto = resto.substring(objeto.end()).trim();
            if (resto.isEmpty()) break;
            if (!resto.startsWith(",") || resto.substring(1).trim().isEmpty()) throw new IOException("JSON inválido: " + arquivo);
            resto = resto.substring(1).trim();
        }
        return lista;
    }

    static Map<String, String> objeto(String... pares) {
        Map<String, String> mapa = new LinkedHashMap<>();
        for (int i = 0; i < pares.length; i += 2) mapa.put(pares[i], pares[i+1]);
        return mapa;
    }

    static void salvar(Path arquivo, List<Map<String, String>> lista) throws IOException {
        List<String> objetos = new ArrayList<>();
        for (Map<String, String> mapa : lista) {
            List<String> campos = new ArrayList<>();
            for (Map.Entry<String, String> campo : mapa.entrySet()) {
                campos.add("    " + codificar(campo.getKey()) + ": " + codificar(campo.getValue()));
            }
            objetos.add("  {\n" + String.join(",\n", campos) + "\n  }");
        }

        Path temporario = arquivo.resolveSibling(arquivo.getFileName() + ".tmp");
        Files.write(temporario, ("[\n" + String.join(",\n", objetos) + "\n]\n").getBytes(StandardCharsets.UTF_8));
        try {
            Files.move(temporario, arquivo, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temporario, arquivo, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String codificar(String texto) {
        StringBuilder saida = new StringBuilder("\"");
        for (char c : texto.toCharArray()) {
            switch (c) {
                case '"': saida.append("\\\""); break;
                case '\\': saida.append("\\\\"); break;
                case '\n': saida.append("\\n"); break;
                case '\r': saida.append("\\r"); break;
                case '\t': saida.append("\\t"); break;
                default:
                    if (c < 32 || c == 127) saida.append(String.format("\\u%04x", (int)c));
                    else saida.append(c);
            }
        }
        return saida.append('"').toString();
    }

    private static String decodificar(String texto) {
        StringBuilder saida = new StringBuilder();
        for (int i = 1; i < texto.length()-1; i++) {
            char c = texto.charAt(i);
            if (c != '\\') { saida.append(c); continue; }
            c = texto.charAt(++i);
            switch (c) {
                case 'n': saida.append('\n'); break;
                case 'r': saida.append('\r'); break;
                case 't': saida.append('\t'); break;
                case 'b': saida.append('\b'); break;
                case 'f': saida.append('\f'); break;
                case 'u': saida.append((char)Integer.parseInt(texto.substring(i+1, i+5), 16)); i += 4; break;
                default: saida.append(c);
            }
        }
        return saida.toString();
    }
}
