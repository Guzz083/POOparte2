package br.edu.unifacisa.atendimento;

import br.edu.unifacisa.atendimento.dao.ConsultaDAO;
import br.edu.unifacisa.atendimento.dao.UsuarioDAO;
import br.edu.unifacisa.atendimento.db.ConexaoBD;
import br.edu.unifacisa.atendimento.exception.PersistenciaException;
import br.edu.unifacisa.atendimento.exception.RegraNegocioException;
import br.edu.unifacisa.atendimento.model.Consulta;
import br.edu.unifacisa.atendimento.model.Medico;
import br.edu.unifacisa.atendimento.model.Paciente;
import br.edu.unifacisa.atendimento.model.Perfil;
import br.edu.unifacisa.atendimento.model.Secretaria;
import br.edu.unifacisa.atendimento.model.Usuario;
import br.edu.unifacisa.atendimento.service.ConsultaService;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;
import java.util.Scanner;

/**
 * Menu de console com todas as operações (RF08).
 * Toda exceção é tratada aqui e vira uma mensagem clara (RN08).
 */
public class Main {

    private static final DateTimeFormatter FORMATO_DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter FORMATO_DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final Scanner entrada = new Scanner(System.in);
    private final UsuarioDAO usuarioDAO = new UsuarioDAO();
    private final ConsultaService consultaService = new ConsultaService(new ConsultaDAO());

    public static void main(String[] args) {
        // RF03: testa a conexão e mostra sucesso ou erro
        try (Connection conexao = ConexaoBD.getConnection()) {
            System.out.println("Conexão com o banco realizada com sucesso! (banco: "
                    + conexao.getCatalog() + ")");
        } catch (SQLException e) {
            System.out.println("Erro ao conectar com o banco de dados: " + e.getMessage());
            return;
        } catch (IllegalStateException e) {
            System.out.println("Erro de configuração: " + e.getMessage());
            return;
        }
        new Main().menuPrincipal();
    }

    // ================================================================ menus

    private void menuPrincipal() {
        while (true) {
            System.out.println();
            System.out.println("===== SISTEMA DE ATENDIMENTO MÉDICO =====");
            System.out.println("1. Usuários");
            System.out.println("2. Consultas");
            System.out.println("0. Sair");
            switch (lerInteiro("Escolha uma opção: ")) {
                case 1 -> menuUsuarios();
                case 2 -> menuConsultas();
                case 0 -> {
                    System.out.println("Até logo!");
                    return;
                }
                default -> System.out.println("Opção inválida.");
            }
        }
    }

    private void menuUsuarios() {
        while (true) {
            System.out.println();
            System.out.println("----- USUÁRIOS -----");
            System.out.println("1. Cadastrar");
            System.out.println("2. Listar todos");
            System.out.println("3. Buscar por id");
            System.out.println("4. Buscar por e-mail");
            System.out.println("5. Editar");
            System.out.println("6. Excluir");
            System.out.println("7. Conferir senha (login)");
            System.out.println("0. Voltar");
            int opcao = lerInteiro("Escolha uma opção: ");
            if (opcao == 0) {
                return;
            }
            executar(() -> {
                switch (opcao) {
                    case 1 -> cadastrarUsuario();
                    case 2 -> listarUsuarios();
                    case 3 -> buscarUsuarioPorId();
                    case 4 -> buscarUsuarioPorEmail();
                    case 5 -> editarUsuario();
                    case 6 -> excluirUsuario();
                    case 7 -> conferirSenha();
                    default -> System.out.println("Opção inválida.");
                }
            });
        }
    }

    private void menuConsultas() {
        while (true) {
            System.out.println();
            System.out.println("----- CONSULTAS -----");
            System.out.println("1. Agendar");
            System.out.println("2. Cancelar");
            System.out.println("3. Registrar atendimento");
            System.out.println("4. Listar todas");
            System.out.println("5. Listar por médico");
            System.out.println("6. Listar por paciente");
            System.out.println("7. Listar por data");
            System.out.println("0. Voltar");
            int opcao = lerInteiro("Escolha uma opção: ");
            if (opcao == 0) {
                return;
            }
            executar(() -> {
                switch (opcao) {
                    case 1 -> agendarConsulta();
                    case 2 -> cancelarConsulta();
                    case 3 -> registrarAtendimento();
                    case 4 -> mostrarConsultas(consultaService.listarTodas());
                    case 5 -> mostrarConsultas(consultaService.listarPorMedico(escolherMedico().getId()));
                    case 6 -> mostrarConsultas(consultaService.listarPorPaciente(escolherPaciente().getId()));
                    case 7 -> mostrarConsultas(consultaService.listarPorData(lerData("Data (dd/MM/aaaa): ")));
                    default -> System.out.println("Opção inválida.");
                }
            });
        }
    }

    /** RN08: executa uma ação e transforma qualquer exceção em mensagem clara. */
    private void executar(Runnable acao) {
        try {
            acao.run();
        } catch (RegraNegocioException e) {
            System.out.println("[REGRA] " + e.getMessage());
        } catch (IllegalArgumentException e) {
            System.out.println("[DADO INVÁLIDO] " + e.getMessage());
        } catch (PersistenciaException e) {
            System.out.println("[ERRO NO BANCO] " + e.getMessage());
        }
    }

    // ============================================================ usuários (RF05)

    private void cadastrarUsuario() {
        System.out.println("Perfil: 1. Médico  2. Secretária  3. Paciente");
        int perfil = lerInteiro("Escolha o perfil: ");
        if (perfil < 1 || perfil > 3) {
            System.out.println("Perfil inválido.");
            return;
        }
        String nome = lerTexto("Nome: ");
        String email = lerTexto("E-mail: ");
        String senha = lerTexto("Senha (mínimo 6 caracteres): ");

        // Os construtores chamam os setters, que validam (RN01)
        Usuario usuario = switch (perfil) {
            case 1 -> new Medico(0, nome, email, senha,
                    lerTexto("CRM: "), lerOpcional("Especialidade (Enter para pular): "));
            case 2 -> new Secretaria(0, nome, email, senha);
            default -> new Paciente(0, nome, email, senha,
                    lerOpcional("CPF (Enter para pular): "), lerOpcional("Telefone (Enter para pular): "));
        };

        usuarioDAO.inserir(usuario); // a senha vira hash BCrypt dentro do DAO (RN07)
        System.out.println("[OK] Usuário cadastrado com o id " + usuario.getId() + ".");
    }

    private void listarUsuarios() {
        List<Usuario> usuarios = usuarioDAO.listarTodos();
        System.out.println("=== USUÁRIOS (" + usuarios.size() + ") ===");
        usuarios.forEach(System.out::println); // polimorfismo: o toString de cada subclasse
    }

    private void buscarUsuarioPorId() {
        int id = lerInteiro("Id do usuário: ");
        System.out.println(usuarioDAO.buscarPorId(id)
                .map(Usuario::toString)
                .orElse("Nenhum usuário com o id " + id + "."));
    }

    private void buscarUsuarioPorEmail() {
        String email = lerTexto("E-mail: ");
        System.out.println(usuarioDAO.buscarPorEmail(email)
                .map(Usuario::toString)
                .orElse("Nenhum usuário com esse e-mail."));
    }

    private void editarUsuario() {
        Usuario usuario = buscarUsuarioObrigatorio(lerInteiro("Id do usuário a editar: "));
        System.out.println("Editando: " + usuario);
        System.out.println("(Aperte Enter para manter o valor atual.)");

        String nome = lerOpcional("Nome [" + usuario.getNome() + "]: ");
        if (nome != null) usuario.setNome(nome);
        String email = lerOpcional("E-mail [" + usuario.getEmail() + "]: ");
        if (email != null) usuario.setEmail(email);
        String senha = lerOpcional("Nova senha: ");
        if (senha != null) usuario.setSenha(senha); // o DAO gera o novo hash (RN07)

        if (usuario instanceof Medico medico) {
            String crm = lerOpcional("CRM [" + valor(medico.getCrm()) + "]: ");
            if (crm != null) medico.setCrm(crm);
            String especialidade = lerOpcional("Especialidade [" + valor(medico.getEspecialidade()) + "]: ");
            if (especialidade != null) medico.setEspecialidade(especialidade);
        } else if (usuario instanceof Paciente paciente) {
            String cpf = lerOpcional("CPF [" + valor(paciente.getCpf()) + "]: ");
            if (cpf != null) paciente.setCpf(cpf);
            String telefone = lerOpcional("Telefone [" + valor(paciente.getTelefone()) + "]: ");
            if (telefone != null) paciente.setTelefone(telefone);
        }

        usuarioDAO.atualizar(usuario);
        System.out.println("[OK] Usuário atualizado: " + usuario);
    }

    private void excluirUsuario() {
        Usuario usuario = buscarUsuarioObrigatorio(lerInteiro("Id do usuário a excluir: "));
        String confirma = lerTexto("Excluir " + usuario.getNome() + "? (s/n): ");
        if (confirma.equalsIgnoreCase("s")) {
            usuarioDAO.excluir(usuario.getId());
            System.out.println("[OK] Usuário excluído.");
        } else {
            System.out.println("Exclusão cancelada.");
        }
    }

    /** Mostra que a senha gravada em hash confere, como faria o login do sistema web. */
    private void conferirSenha() {
        String email = lerTexto("E-mail: ");
        String senha = lerTexto("Senha: ");
        Optional<Usuario> usuario = usuarioDAO.autenticar(email, senha);
        System.out.println(usuario
                .map(u -> "[OK] Senha correta. Bem-vindo(a), " + u.getNome() + " (" + u.getPerfil() + ").")
                .orElse("[RECUSADO] E-mail ou senha inválidos."));
    }

    // ========================================================= consultas (RF06/07)

    private void agendarConsulta() {
        Paciente paciente = escolherPaciente();
        Medico medico = escolherMedico();
        LocalDateTime dataHora = lerDataHora("Data e hora (dd/MM/aaaa HH:mm): ");
        Consulta consulta = consultaService.agendar(paciente, medico, dataHora);
        System.out.println("[OK] Consulta agendada: " + consulta);
    }

    private void cancelarConsulta() {
        int id = lerInteiro("Id da consulta a cancelar: ");
        Consulta consulta = consultaService.cancelar(id);
        System.out.println("[OK] Consulta cancelada: " + consulta);
    }

    private void registrarAtendimento() {
        int id = lerInteiro("Id da consulta: ");
        Medico medico = escolherMedico(); // quem está registrando
        String observacoes = lerTexto("Observações / diagnóstico: ");
        Consulta consulta = consultaService.registrarAtendimento(id, medico, observacoes);
        System.out.println("[OK] Atendimento registrado: " + consulta);
    }

    private void mostrarConsultas(List<Consulta> consultas) {
        System.out.println("=== CONSULTAS (" + consultas.size() + ") ===");
        consultas.forEach(System.out::println);
    }

    // ========================================================= escolhas

    private Paciente escolherPaciente() {
        System.out.println("Pacientes:");
        usuarioDAO.listarPorPerfil(Perfil.PACIENTE)
                .forEach(u -> System.out.println("  " + u.getId() + " - " + u.getNome()));
        int id = lerInteiro("Id do paciente: ");
        if (buscarUsuarioObrigatorio(id) instanceof Paciente paciente) {
            return paciente;
        }
        throw new RegraNegocioException("O id " + id + " não é de um paciente.");
    }

    private Medico escolherMedico() {
        System.out.println("Médicos:");
        usuarioDAO.listarPorPerfil(Perfil.MEDICO)
                .forEach(u -> System.out.println("  " + u.getId() + " - " + u.getNome()));
        int id = lerInteiro("Id do médico: ");
        if (buscarUsuarioObrigatorio(id) instanceof Medico medico) {
            return medico;
        }
        throw new RegraNegocioException("O id " + id + " não é de um médico.");
    }

    private Usuario buscarUsuarioObrigatorio(int id) {
        return usuarioDAO.buscarPorId(id)
                .orElseThrow(() -> new RegraNegocioException("Usuário não encontrado: id " + id + "."));
    }

    // ========================================================= leitura do teclado

    private String lerTexto(String rotulo) {
        System.out.print(rotulo);
        return entrada.nextLine().trim();
    }

    /** Devolve null quando a pessoa só aperta Enter. */
    private String lerOpcional(String rotulo) {
        String texto = lerTexto(rotulo);
        return texto.isEmpty() ? null : texto;
    }

    private int lerInteiro(String rotulo) {
        while (true) {
            String texto = lerTexto(rotulo);
            try {
                return Integer.parseInt(texto);
            } catch (NumberFormatException e) {
                System.out.println("Digite um número inteiro.");
            }
        }
    }

    private LocalDateTime lerDataHora(String rotulo) {
        while (true) {
            try {
                return LocalDateTime.parse(lerTexto(rotulo), FORMATO_DATA_HORA);
            } catch (DateTimeParseException e) {
                System.out.println("Data inválida. Use o formato dd/MM/aaaa HH:mm, por exemplo 20/12/2026 14:30.");
            }
        }
    }

    private LocalDate lerData(String rotulo) {
        while (true) {
            try {
                return LocalDate.parse(lerTexto(rotulo), FORMATO_DATA);
            } catch (DateTimeParseException e) {
                System.out.println("Data inválida. Use o formato dd/MM/aaaa, por exemplo 20/12/2026.");
            }
        }
    }

    private static String valor(String texto) {
        return texto == null ? "-" : texto;
    }
}
