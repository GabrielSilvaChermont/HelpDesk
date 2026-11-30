package helpdesk.modelo;

import java.util.ArrayList;
import java.util.List;

// Guarda as informações de um chamado, incluindo a conversa com o técnico.
public class Chamado {
    public String id, usuario, data, titulo, descricao, categoria;
    public String status = "Aberto";
    public String prioridade = "Média";
    public String historico = ""; // Mantém conversas da versão anterior.
    public final List<Mensagem> mensagens = new ArrayList<>();

    // Cada mensagem guarda quem enviou, a data, o texto e a imagem (se houver).
    public static class Mensagem {
        public final String autor, data, texto, imagem;

        public Mensagem(String autor, String data, String texto, String imagem) {
            this.autor = autor;
            this.data = data;
            this.texto = texto;
            this.imagem = imagem;
        }
    }

    public Chamado(String id, String usuario, String data, String titulo,
                   String descricao, String categoria) {
        this.id = id;
        this.usuario = usuario;
        this.data = data;
        this.titulo = titulo;
        this.descricao = descricao;
        this.categoria = categoria;
    }

    // Define como o chamado aparece na lista da interface.
    public String toString() {
        return "#" + id + " | " + titulo + " | " + usuario + " | " + data + " | " + status;
    }
}
