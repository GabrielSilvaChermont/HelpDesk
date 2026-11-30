package helpdesk.dados;

import helpdesk.modelo.Chamado;
import helpdesk.modelo.Chamado.Mensagem;
import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class Dados {
    public static final String[] CATEGORIAS = {"Hardware", "Software", "Internet / Rede", "Acesso / Senha", "Outros"};
    public static final String[] PRIORIDADES = {"Baixa", "Média", "Alta", "Urgente"};
    private final List<Chamado> chamados = new ArrayList<>();
    private final Path arquivo;
    private int proximoId = 1;

    // Carrega os chamados e as conversas quando o programa inicia.
    public Dados(Path arquivo) throws IOException {
        this.arquivo = arquivo;
        for (Map<String, String> item : Json.ler(arquivo)) {
            Chamado c = new Chamado(item.get("id"), item.get("usuario"), item.get("data"),
                    item.get("titulo"), item.get("descricao"), item.get("categoria"));
            c.status = item.get("status");
            c.prioridade = item.getOrDefault("prioridade", "Média");
            c.historico = item.getOrDefault("historico", "");
            chamados.add(c);
            proximoId = Math.max(proximoId, Integer.parseInt(c.id) + 1);
        }
        // As mensagens são guardadas separadamente, ligadas pelo número do chamado.
        Path mensagens = arquivo.resolveSibling("mensagens.json");
        if (Files.exists(mensagens)) {
            for (Map<String, String> item : Json.ler(mensagens)) {
                for (Chamado c : chamados) {
                    if (c.id.equals(item.get("chamado"))) {
                        c.mensagens.add(new Mensagem(item.get("autor"), item.get("data"),
                                item.get("texto"), item.getOrDefault("imagem", "")));
                        break;
                    }
                }
            }
        }
    }

    // Contas fixas para demonstrar os dois perfis, sem cadastro adicional.
    public boolean login(String usuario, String senha) {
        return senha.equals("123") && (usuario.equals("usuario") ||
                usuario.equals("tecnico") || usuario.equals("cliente2"));
    }

    public boolean tecnico(String usuario) {
        return usuario.equals("tecnico");
    }

    // O técnico vê a fila de suporte; o cliente vê apenas seus chamados.
    public List<Chamado> listar(String usuario) {
        List<Chamado> lista = new ArrayList<>();
        for (Chamado c : chamados) {
            if (tecnico(usuario) || c.usuario.equals(usuario)) lista.add(c);
        }
        return lista;
    }

    public boolean podeEditar(String usuario, Chamado c) {
        return chamados.contains(c) && c.usuario.equals(usuario) &&
                c.status.equals("Aberto") && c.historico.isEmpty() && c.mensagens.isEmpty();
    }

    public void abrir(String usuario, String titulo, String descricao, String categoria, String prioridade) {
        if (tecnico(usuario)) throw new IllegalArgumentException("Apenas clientes podem abrir chamados.");
        validar(titulo, descricao, categoria, prioridade);
        Chamado c = new Chamado(String.valueOf(proximoId++), usuario, agora(), titulo, descricao, categoria);
        c.prioridade = prioridade;
        chamados.add(c);
        try { salvar(); } catch (IllegalStateException e) { chamados.remove(c); throw e; }
    }

    public void editar(String usuario, Chamado c, String titulo, String descricao, String categoria, String prioridade) {
        if (!podeEditar(usuario, c)) throw new IllegalArgumentException("Este chamado não pode mais ser editado.");
        validar(titulo, descricao, categoria, prioridade);
        String t = c.titulo, d = c.descricao, cat = c.categoria, pr = c.prioridade;
        c.titulo = titulo; c.descricao = descricao; c.categoria = categoria; c.prioridade = prioridade;
        try { salvar(); } catch (IllegalStateException e) {
            c.titulo = t; c.descricao = d; c.categoria = cat; c.prioridade = pr; throw e;
        }
    }

    public void excluir(String usuario, Chamado c) {
        if (!podeEditar(usuario, c)) throw new IllegalArgumentException("Este chamado não pode mais ser excluído.");
        int posicao = chamados.indexOf(c);
        chamados.remove(c);
        try { salvar(); } catch (IllegalStateException e) { chamados.add(posicao, c); throw e; }
    }

    public void alterarStatus(String usuario, Chamado c, String status) {
        if (!tecnico(usuario) || !listar(usuario).contains(c) || c.status.equals("Finalizado") ||
                !Arrays.asList("Em atendimento", "Pendente", "Finalizado").contains(status))
            throw new IllegalArgumentException("Alteração de status não permitida.");
        String anterior = c.status;
        c.status = status;
        try { salvar(); } catch (IllegalStateException e) { c.status = anterior; throw e; }
    }

    // As duas sessões compartilham a mesma lista de mensagens.
    public void enviar(String usuario, Chamado c, String texto, Path foto) {
        if (!listar(usuario).contains(c) || c.status.equals("Finalizado"))
            throw new IllegalArgumentException("Chat indisponível.");
        if (foto == null || !texto.isEmpty()) textoValido(texto, 500, "Mensagem");

        String imagem = "";
        try {
            if (foto != null) {
                String nome = foto.getFileName().toString().toLowerCase(Locale.ROOT);
                if (!nome.endsWith(".png") && !nome.endsWith(".jpg") && !nome.endsWith(".jpeg"))
                    throw new IllegalArgumentException("Selecione uma imagem PNG ou JPG.");
                if (Files.size(foto) > 5 * 1024 * 1024 || ImageIO.read(foto.toFile()) == null)
                    throw new IllegalArgumentException("Imagem inválida ou maior que 5 MB.");
                imagem = UUID.randomUUID() + nome.substring(nome.lastIndexOf('.'));
                Files.createDirectories(arquivo.resolveSibling("anexos"));
                Files.copy(foto, caminhoImagem(imagem));
            }
            Mensagem mensagem = new Mensagem(usuario, agora(), texto, imagem);
            c.mensagens.add(mensagem);
            try {
                salvarMensagens();
            } catch (IOException e) {
                c.mensagens.remove(mensagem);
                throw e;
            }
        } catch (IOException e) {
            if (!imagem.isEmpty()) {
                try { Files.deleteIfExists(caminhoImagem(imagem)); } catch (IOException ignorado) { }
            }
            throw new IllegalStateException("Não foi possível salvar a mensagem ou imagem.", e);
        }
    }

    public Path caminhoImagem(String imagem) {
        return arquivo.resolveSibling("anexos").resolve(Path.of(imagem).getFileName());
    }

    private void salvarMensagens() throws IOException {
        List<Map<String, String>> lista = new ArrayList<>();
        for (Chamado c : chamados) {
            for (Mensagem m : c.mensagens) {
                lista.add(Json.objeto("chamado", c.id, "autor", m.autor, "data", m.data,
                        "texto", m.texto, "imagem", m.imagem));
            }
        }
        Json.salvar(arquivo.resolveSibling("mensagens.json"), lista);
    }

    private void validar(String titulo, String descricao, String categoria, String prioridade) {
        if (!Arrays.asList(PRIORIDADES).contains(prioridade))
            throw new IllegalArgumentException("Selecione uma prioridade.");
        textoValido(titulo, 80, "Título");
        textoValido(descricao, 1000, "Descrição");
        if (!Arrays.asList(CATEGORIAS).contains(categoria))
            throw new IllegalArgumentException("Selecione uma categoria.");
    }

    private void textoValido(String texto, int limite, String campo) {
        if (texto.trim().isEmpty() || texto.length() > limite)
            throw new IllegalArgumentException(campo + ": informe de 1 a " + limite + " caracteres.");
    }

    private String agora() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
    }

    // Converte os chamados para JSON e grava o arquivo após cada alteração.
    private void salvar() {
        List<Map<String, String>> lista = new ArrayList<>();
        for (Chamado c : chamados) {
            lista.add(Json.objeto("id", c.id, "usuario", c.usuario, "data", c.data,
                    "titulo", c.titulo, "descricao", c.descricao, "categoria", c.categoria,
                    "status", c.status, "prioridade", c.prioridade, "historico", c.historico));
        }
        try { Json.salvar(arquivo, lista); }
        catch (IOException e) { throw new IllegalStateException("Não foi possível salvar o arquivo JSON.", e); }
    }
}
