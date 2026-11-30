package helpdesk;

import helpdesk.dados.Dados;
import helpdesk.modelo.Chamado;
import helpdesk.modelo.Chamado.Mensagem;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Paths;
import java.util.List;
import javax.swing.table.DefaultTableModel;
import java.util.ArrayList;
import java.util.Locale;
import java.nio.file.Files;
import java.nio.file.Path;

public class Main {
    private Dados dados;
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new Main().iniciar());
    }

    private void iniciar() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            Path arquivo = Paths.get("dados/chamados.json").toAbsolutePath();
            if (!Files.exists(arquivo)) {
                throw new IllegalStateException("Abra no VS Code a pasta que contém src e dados.\nArquivo não encontrado: " + arquivo);
            }
            dados = new Dados(arquivo);
            login();
        } catch (Exception e) {
            JOptionPane.showMessageDialog(null, "Erro ao iniciar: " + e.getMessage());
        }
    }

    // TELA 1 - Login. Fica aberta para entrar com os dois perfis.
    private void login() {
        JFrame janela = new JFrame("HelpDesk - Login");
        janela.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        JPanel painel = new JPanel(new GridLayout(0, 1, 8, 8));
        painel.setBorder(BorderFactory.createEmptyBorder(24, 36, 24, 36));
        painel.add(titulo("Central de chamados", 21));
        JTextField usuario = new JTextField();
        JPasswordField senha = new JPasswordField();
        painel.add(new JLabel("Usuário:")); painel.add(usuario);
        painel.add(new JLabel("Senha:")); painel.add(senha);
        JButton entrar = botao("Entrar", () -> {
            String u = usuario.getText().trim();
            String s = new String(senha.getPassword());
            if (u.isEmpty() || s.trim().isEmpty() || u.length() > 40 || s.length() > 40) {
                aviso(janela, "Preencha os campos (até 40 caracteres).");
            } else if (dados.login(u, s)) {
                menu(janela, u);
                usuario.setText(""); senha.setText("");
            } else aviso(janela, "Usuário ou senha incorretos.");
        });
        painel.add(entrar);
        janela.setContentPane(painel);
        janela.getRootPane().setDefaultButton(entrar);
        janela.setSize(360, 300);
        janela.setLocationRelativeTo(null);
        janela.setVisible(true);
    }

    // TELA 2 - Menu principal de acordo com o perfil.
    private void menu(Window pai, String usuario) {
        JDialog janela = janela(pai, "HelpDesk - " + usuario, 600, 350);
        boolean tecnico = dados.tecnico(usuario);
        JPanel cabecalho = new JPanel(new GridLayout(2, 1, 0, 5));
        cabecalho.add(titulo(tecnico ? "Área do técnico" : "Área do usuário", 22));
        cabecalho.add(new JLabel("Conectado: " + usuario));
        janela.add(cabecalho, BorderLayout.NORTH);

        JPanel painel = new JPanel(new GridLayout(0, 2, 10, 10));
        painel.setBorder(BorderFactory.createTitledBorder("Chamados"));
        if (!tecnico) painel.add(botao("Novo chamado", () -> formulario(janela, usuario, null)));
        painel.add(botao(tecnico ? "Fila de chamados" : "Meus chamados", () -> lista(janela, usuario, "Todos")));
        painel.add(botao("Abertos", () -> lista(janela, usuario, "Aberto")));
        painel.add(botao("Em atendimento", () -> lista(janela, usuario, "Em atendimento")));
        painel.add(botao("Pendentes", () -> lista(janela, usuario, "Pendente")));
        painel.add(botao("Finalizados", () -> lista(janela, usuario, "Finalizado")));
        janela.add(painel, BorderLayout.CENTER);
        JLabel total = new JLabel();
        JPanel rodape = new JPanel(new BorderLayout());
        rodape.add(total, BorderLayout.WEST);
        rodape.add(botao("Sair", janela::dispose), BorderLayout.EAST);
        janela.add(rodape, BorderLayout.SOUTH);
        atualizar(janela, () -> total.setText("Total de chamados: " + dados.listar(usuario).size()));
        janela.setVisible(true);
    }

    // TELA 3 - O mesmo formulário cria e edita chamados.
    private void formulario(Window pai, String usuario, Chamado c) {
        JDialog janela = janela(pai, c == null ? "Novo chamado" : "Editar chamado", 580, 520);
        JTextField titulo = new JTextField();
        JComboBox<String> categoria = new JComboBox<>(Dados.CATEGORIAS);
        categoria.setSelectedIndex(-1);
        JComboBox<String> prioridade = new JComboBox<>(Dados.PRIORIDADES);
        prioridade.setSelectedItem("Média");
        JTextArea descricao = area(true);
        JPanel campos = new JPanel(new GridLayout(0, 1, 5, 5));
        campos.add(new JLabel("Título (até 80 caracteres):")); campos.add(titulo);
        campos.add(new JLabel("Categoria:")); campos.add(categoria);
        campos.add(new JLabel("Prioridade:")); campos.add(prioridade);
        campos.add(new JLabel("Descrição (até 1000 caracteres):"));
        janela.add(campos, BorderLayout.NORTH);
        janela.add(new JScrollPane(descricao), BorderLayout.CENTER);
        if (c != null) {
            titulo.setText(c.titulo); categoria.setSelectedItem(c.categoria); descricao.setText(c.descricao); prioridade.setSelectedItem(c.prioridade);
        }
        janela.add(botoes(botao("Cancelar", janela::dispose), botao("Salvar", () -> executar(janela, () -> {
            String t = titulo.getText().trim(), d = descricao.getText().trim();
            String cat = (String) categoria.getSelectedItem();
            if (c == null) dados.abrir(usuario, t, d, cat, (String) prioridade.getSelectedItem());
            else dados.editar(usuario, c, t, d, cat, (String) prioridade.getSelectedItem());
            aviso(janela, "Chamado salvo!");
            janela.dispose();
        }))), BorderLayout.SOUTH);
        janela.setVisible(true);
    }

    // TELA 4 - Mostra a fila do técnico ou os chamados do cliente.
    private void lista(Window pai, String usuario, String filtroInicial) {
        JDialog janela = janela(pai, dados.tecnico(usuario) ? "Fila de chamados" : "Meus chamados", 1080, 480);
        JTextField busca = new JTextField(20);
        JComboBox<String> filtro = new JComboBox<>(new String[]{"Todos", "Aberto", "Em atendimento", "Pendente", "Finalizado"});
        filtro.setSelectedItem(filtroInicial);
        JComboBox<String> prioridade = new JComboBox<>(new String[]{"Todas", "Baixa", "Média", "Alta", "Urgente"});
        JPanel filtros = new JPanel(new FlowLayout(FlowLayout.LEFT));
        filtros.add(new JLabel("Buscar:")); filtros.add(busca);
        filtros.add(new JLabel("Status:")); filtros.add(filtro);
        filtros.add(new JLabel("Prioridade:")); filtros.add(prioridade);
        janela.add(filtros, BorderLayout.NORTH);
        DefaultTableModel modelo = new DefaultTableModel(new String[]{"Nº", "Título", "Solicitante", "Data", "Categoria", "Prioridade", "Status"}, 0) {
            public boolean isCellEditable(int linha, int coluna) { return false; }
        };
        JTable tabela = new JTable(modelo);
        tabela.setRowHeight(27);
        tabela.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tabela.getColumnModel().getColumn(0).setPreferredWidth(35);
        tabela.getColumnModel().getColumn(1).setPreferredWidth(200);
        tabela.getColumnModel().getColumn(3).setPreferredWidth(130);
        tabela.getColumnModel().getColumn(6).setPreferredWidth(120);
        List<Chamado> visiveis = new ArrayList<>();
        Runnable carregar = () -> {
            int linha = tabela.getSelectedRow();
            String id = linha < 0 ? "" : visiveis.get(linha).id;
            String termo = busca.getText().trim().toLowerCase(Locale.ROOT);
            modelo.setRowCount(0);
            visiveis.clear();
            for (Chamado c : dados.listar(usuario)) {
                String texto = (c.id + " " + c.titulo + " " + c.usuario + " " + c.categoria + " " + c.descricao).toLowerCase(Locale.ROOT);
                if (!texto.contains(termo)) continue;
                if (!filtro.getSelectedItem().equals("Todos") && !filtro.getSelectedItem().equals(c.status)) continue;
                if (!prioridade.getSelectedItem().equals("Todas") && !prioridade.getSelectedItem().equals(c.prioridade)) continue;
                visiveis.add(c);
                modelo.addRow(new Object[]{c.id, c.titulo, c.usuario, c.data, c.categoria, c.prioridade, c.status});
                if (id.equals(c.id)) tabela.setRowSelectionInterval(visiveis.size()-1, visiveis.size()-1);
            }
        };
        filtros.add(botao("Pesquisar", carregar));
        busca.addActionListener(e -> carregar.run());
        filtro.addActionListener(e -> carregar.run());
        prioridade.addActionListener(e -> carregar.run());
        janela.add(new JScrollPane(tabela), BorderLayout.CENTER);
        janela.add(botoes(botao("Ver detalhes", () -> {
            int linha = tabela.getSelectedRow();
            if (linha < 0) aviso(janela, "Selecione um chamado.");
            else detalhes(janela, usuario, visiveis.get(linha));
        }), botao("Fechar", janela::dispose)), BorderLayout.SOUTH);
        atualizar(janela, carregar);
        janela.setVisible(true);
    }

    // TELA 5 - Exibe o chamado e permite alterar status, editar ou excluir.
    private void detalhes(Window pai, String usuario, Chamado c) {
        JDialog janela = janela(pai, "Chamado #" + c.id, 720, 460);
        JTextArea info = area(false);
        janela.add(new JScrollPane(info), BorderLayout.CENTER);
        JButton chat = botao("Chat", () -> chat(janela, usuario, c));
        JPanel acoes = botoes(chat);
        JButton editar = botao("Editar", () -> formulario(janela, usuario, c));
        JButton excluir = botao("Excluir", () -> {
            if (JOptionPane.showConfirmDialog(janela, "Excluir chamado?", "Confirmação", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION)
                executar(janela, () -> { dados.excluir(usuario, c); janela.dispose(); });
        });
        JComboBox<String> status = new JComboBox<>(new String[]{"Em atendimento", "Pendente", "Finalizado"});
        status.setSelectedItem(c.status);
        JButton salvar = botao("Alterar status", () -> executar(janela, () ->
                dados.alterarStatus(usuario, c, (String) status.getSelectedItem())));
        if (dados.tecnico(usuario)) { acoes.add(status); acoes.add(salvar); }
        else { acoes.add(editar); acoes.add(excluir); }
        acoes.add(botao("Fechar", janela::dispose));
        janela.add(acoes, BorderLayout.SOUTH);
        atualizar(janela, () -> {
            if (!dados.listar(usuario).contains(c)) { janela.dispose(); return; }
            String texto = "Título: " + c.titulo + "\nSolicitante: " + c.usuario +
                    "\nData: " + c.data + "\nCategoria: " + c.categoria + "\nPrioridade: " + c.prioridade + "\nStatus: " + c.status +
                    "\n\nDescrição:\n" + c.descricao;
            if (!texto.equals(info.getText())) info.setText(texto);
            editar.setEnabled(dados.podeEditar(usuario, c));
            excluir.setEnabled(editar.isEnabled());
            salvar.setEnabled(!c.status.equals("Finalizado"));
            status.setEnabled(salvar.isEnabled());
        });
        janela.setVisible(true);
    }

    // TELA 6 - Conversa com mensagens próprias à direita e recebidas à esquerda.
    private void chat(Window pai, String usuario, Chamado c) {
        JDialog janela = janela(pai, "Chat - " + usuario, 640, 560);
        JPanel mensagens = new JPanel();
        mensagens.setLayout(new BoxLayout(mensagens, BoxLayout.Y_AXIS));
        mensagens.setBackground(new Color(238, 239, 235));
        JScrollPane rolagem = new JScrollPane(mensagens);
        rolagem.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        janela.add(titulo("Chamado nº " + c.id + " | " + (dados.tecnico(usuario) ? c.usuario : "Técnico"), 18), BorderLayout.NORTH);
        janela.add(rolagem, BorderLayout.CENTER);

        if (!c.historico.isEmpty()) {
            JTextArea antigo = area(false);
            antigo.setText("Histórico anterior:\n" + c.historico);
            mensagens.add(antigo);
        }
        JTextArea texto = area(true);
        texto.setRows(2);
        JButton enviar = botao("Enviar", () -> executar(janela, () -> {
            dados.enviar(usuario, c, texto.getText().trim(), null);
            texto.setText("");
        }));
        JButton anexar = botao("Anexar imagem", () -> {
            JFileChooser seletor = new JFileChooser();
            seletor.setFileFilter(new FileNameExtensionFilter("Imagens PNG e JPG", "png", "jpg", "jpeg"));
            seletor.setAcceptAllFileFilterUsed(false);
            if (seletor.showOpenDialog(janela) == JFileChooser.APPROVE_OPTION) {
                executar(janela, () -> {
                    dados.enviar(usuario, c, texto.getText().trim(), seletor.getSelectedFile().toPath());
                    texto.setText("");
                });
            }
        });
        JLabel estado = new JLabel();
        JPanel rodape = new JPanel(new BorderLayout(5, 5));
        rodape.add(estado, BorderLayout.NORTH);
        rodape.add(new JScrollPane(texto), BorderLayout.CENTER);
        rodape.add(botoes(anexar, enviar, botao("Fechar", janela::dispose)), BorderLayout.SOUTH);
        janela.add(rodape, BorderLayout.SOUTH);

        int[] exibidas = {0};
        atualizar(janela, () -> {
            if (!dados.listar(usuario).contains(c)) { janela.dispose(); return; }
            boolean nova = exibidas[0] < c.mensagens.size();
            while (exibidas[0] < c.mensagens.size()) {
                Mensagem m = c.mensagens.get(exibidas[0]++);
                mensagens.add(balao(janela, m, usuario));
            }
            if (nova) {
                mensagens.revalidate();
                mensagens.repaint();
                SwingUtilities.invokeLater(() -> rolagem.getVerticalScrollBar().setValue(
                        rolagem.getVerticalScrollBar().getMaximum()));
            }
            boolean ativo = !c.status.equals("Finalizado");
            estado.setText(ativo ? "Mensagem (até 500 caracteres) - " + c.status : "Chamado finalizado. Somente leitura.");
            enviar.setEnabled(ativo); anexar.setEnabled(ativo); texto.setEnabled(ativo);
        });
        janela.setVisible(true);
    }

    // A posição e a cor do balão dependem de quem está conectado.
    private JPanel balao(Window pai, Mensagem m, String usuario) {
        boolean minha = m.autor.equals(usuario);
        Color cor = minha ? new Color(220, 248, 198) : Color.WHITE;
        JPanel linha = new JPanel(new FlowLayout(minha ? FlowLayout.RIGHT : FlowLayout.LEFT, 10, 5));
        linha.setOpaque(false);
        JPanel caixa = new JPanel(new BorderLayout(4, 4));
        caixa.setBackground(cor);
        caixa.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        caixa.add(new JLabel(minha ? "Você" : m.autor), BorderLayout.NORTH);
        JPanel conteudo = new JPanel(new BorderLayout(3, 3));
        conteudo.setOpaque(false);
        if (!m.texto.isEmpty()) {
            JTextArea texto = new JTextArea(m.texto, 0, 25);
            texto.setLineWrap(true); texto.setWrapStyleWord(true);
            texto.setEditable(false); texto.setOpaque(false);
            texto.setSize(255, Short.MAX_VALUE);
            texto.setPreferredSize(new Dimension(255, texto.getPreferredSize().height));
            conteudo.add(texto, BorderLayout.NORTH);
        }
        if (!m.imagem.isEmpty()) {
            ImageIcon foto = miniatura(m.imagem, 250, 180);
            JButton ver = botao(foto == null ? "Imagem indisponível" : "Ver imagem", () -> {
                ImageIcon original = new ImageIcon(dados.caminhoImagem(m.imagem).toString());
                if (original.getIconWidth() <= 0) aviso(pai, "Imagem não encontrada.");
                else {
                    JScrollPane fotoOriginal = new JScrollPane(new JLabel(original));
                    Dimension tela = Toolkit.getDefaultToolkit().getScreenSize();
                    fotoOriginal.setPreferredSize(new Dimension(
                            Math.min(original.getIconWidth() + 20, tela.width - 120),
                            Math.min(original.getIconHeight() + 20, tela.height - 180)));
                    JOptionPane.showMessageDialog(pai, fotoOriginal, "Imagem do chamado", JOptionPane.PLAIN_MESSAGE);
                }
            });
            if (foto != null) {
                ver.setIcon(foto);
                ver.setVerticalTextPosition(SwingConstants.BOTTOM);
                ver.setHorizontalTextPosition(SwingConstants.CENTER);
            }
            conteudo.add(ver, BorderLayout.CENTER);
        }
        caixa.add(conteudo, BorderLayout.CENTER);
        JLabel hora = new JLabel(m.data, SwingConstants.RIGHT);
        hora.setFont(hora.getFont().deriveFont(11f));
        hora.setForeground(Color.DARK_GRAY);
        caixa.add(hora, BorderLayout.SOUTH);
        linha.add(caixa);
        linha.setMaximumSize(new Dimension(Integer.MAX_VALUE, linha.getPreferredSize().height));
        return linha;
    }

    // Redimensiona só a visualização, mantendo a foto original no disco.
    private ImageIcon miniatura(String imagem, int largura, int altura) {
        ImageIcon original = new ImageIcon(dados.caminhoImagem(imagem).toString());
        if (original.getIconWidth() <= 0 || original.getIconHeight() <= 0) return null;
        double escala = Math.min(1.0, Math.min((double) largura / original.getIconWidth(),
                (double) altura / original.getIconHeight()));
        return new ImageIcon(original.getImage().getScaledInstance(
                Math.max(1, (int) (original.getIconWidth() * escala)),
                Math.max(1, (int) (original.getIconHeight() * escala)), Image.SCALE_SMOOTH));
    }

    // Pequenos métodos para não repetir código de interface nas seis telas.
    private JDialog janela(Window pai, String titulo, int largura, int altura) {
        JDialog j = new JDialog(pai, titulo, Dialog.ModalityType.MODELESS);
        j.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        j.setSize(largura, altura); j.setLocationRelativeTo(pai);
        ((JPanel) j.getContentPane()).setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
        j.getContentPane().setLayout(new BorderLayout(10, 10));
        return j;
    }
    private JButton botao(String texto, Runnable acao) {
        JButton b = new JButton(texto);
        b.addActionListener(e -> acao.run());
        return b;
    }
    private JLabel titulo(String texto, int tamanho) {
        JLabel label = new JLabel(texto);
        label.setFont(label.getFont().deriveFont(Font.BOLD, (float) tamanho));
        return label;
    }
    private JPanel botoes(JButton... botoes) {
        JPanel painel = new JPanel();
        for (JButton b : botoes) painel.add(b);
        return painel;
    }
    private JTextArea area(boolean editavel) {
        JTextArea a = new JTextArea();
        a.setEditable(editavel); a.setLineWrap(true); a.setWrapStyleWord(true);
        a.setMargin(new Insets(8, 8, 8, 8));
        return a;
    }
    private void atualizar(Window janela, Runnable acao) {
        acao.run();
        Timer timer = new Timer(1000, e -> acao.run());
        janela.addWindowListener(new WindowAdapter() {
            public void windowClosed(WindowEvent e) { timer.stop(); }
        });
        timer.start();
    }
    private void aviso(Component pai, String texto) {
        JOptionPane.showMessageDialog(pai, texto);
    }
    private void executar(Component pai, Runnable acao) {
        try { acao.run(); }
        catch (IllegalArgumentException | IllegalStateException e) { aviso(pai, e.getMessage()); }
    }
}
