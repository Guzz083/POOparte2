package br.edu.unifacisa.atendimento.dao;

import br.edu.unifacisa.atendimento.exception.RegraNegocioException;
import br.edu.unifacisa.atendimento.model.Medico;
import br.edu.unifacisa.atendimento.model.Paciente;
import br.edu.unifacisa.atendimento.model.Perfil;
import br.edu.unifacisa.atendimento.model.Secretaria;
import br.edu.unifacisa.atendimento.model.Usuario;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mindrot.jbcrypt.BCrypt;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Testa o UsuarioDAO contra o banco MySQL (precisa do db.properties).
 * Cada teste cria os próprios usuários, com e-mails únicos, e os apaga no fim:
 * não depende do dados.sql nem da ordem de execução.
 */
class UsuarioDAOTest {

    private final UsuarioDAO dao = new UsuarioDAO();
    private final List<Integer> criados = new ArrayList<>();

    @AfterEach
    void limpar() {
        for (int id : criados) {
            if (dao.buscarPorId(id).isPresent()) {
                dao.excluir(id);
            }
        }
    }

    private String emailUnico() {
        return "junit-" + UUID.randomUUID() + "@teste.com";
    }

    private <T extends Usuario> T inserir(T usuario) {
        dao.inserir(usuario);
        criados.add(usuario.getId());
        return usuario;
    }

    @Test
    @DisplayName("RF05/RN07: inserir gera o id e grava a senha em hash BCrypt $2a$ custo 10")
    void inserirGravaSenhaEmHash() {
        Medico medico = inserir(new Medico(0, "Dr. JUnit", emailUnico(), "senha123", "CRM-T 1", "Testes"));

        assertTrue(medico.getId() > 0);
        Usuario gravado = dao.buscarPorId(medico.getId()).orElseThrow();
        assertTrue(gravado.getSenha().startsWith("$2a$10$"));
        assertTrue(BCrypt.checkpw("senha123", gravado.getSenha()));
        assertNotEquals("senha123", gravado.getSenha());
    }

    @Test
    @DisplayName("Polimorfismo: buscarPorId devolve a subclasse certa conforme o perfil")
    void devolveSubclasseCerta() {
        int idMedico = inserir(new Medico(0, "Dr. JUnit", emailUnico(), "123456", "CRM-T 2", null)).getId();
        int idSecretaria = inserir(new Secretaria(0, "Sec. JUnit", emailUnico(), "123456")).getId();
        int idPaciente = inserir(new Paciente(0, "Pac. JUnit", emailUnico(), "123456", null, "(83) 90000-0000")).getId();

        Medico medico = assertInstanceOf(Medico.class, dao.buscarPorId(idMedico).orElseThrow());
        assertEquals("CRM-T 2", medico.getCrm());
        assertInstanceOf(Secretaria.class, dao.buscarPorId(idSecretaria).orElseThrow());
        Paciente paciente = assertInstanceOf(Paciente.class, dao.buscarPorId(idPaciente).orElseThrow());
        assertEquals("(83) 90000-0000", paciente.getTelefone());
        assertEquals(Perfil.PACIENTE, paciente.getPerfil());
    }

    @Test
    @DisplayName("RF05/RN07: atualizar troca os dados e a nova senha vira um novo hash")
    void atualizarTrocaSenha() {
        Secretaria secretaria = inserir(new Secretaria(0, "Nome Antigo", emailUnico(), "senhaAntiga"));
        String hashAntigo = secretaria.getSenha();

        secretaria.setNome("Nome Novo");
        secretaria.setSenha("senhaNova");
        dao.atualizar(secretaria);

        Usuario gravado = dao.buscarPorId(secretaria.getId()).orElseThrow();
        assertEquals("Nome Novo", gravado.getNome());
        assertNotEquals(hashAntigo, gravado.getSenha());
        assertTrue(BCrypt.checkpw("senhaNova", gravado.getSenha()));
        assertFalse(BCrypt.checkpw("senhaAntiga", gravado.getSenha()));
    }

    @Test
    @DisplayName("RN07: atualizar sem trocar a senha mantém o mesmo hash")
    void atualizarSemTrocarSenha() {
        Secretaria secretaria = inserir(new Secretaria(0, "Sec. JUnit", emailUnico(), "123456"));
        String hash = secretaria.getSenha();

        secretaria.setNome("Outro Nome");
        dao.atualizar(secretaria);

        assertEquals(hash, dao.buscarPorId(secretaria.getId()).orElseThrow().getSenha());
    }

    @Test
    @DisplayName("RN01: e-mail repetido (mesmo com maiúsculas) é recusado com mensagem em português")
    void emailRepetido() {
        String email = emailUnico();
        inserir(new Secretaria(0, "Primeira", email, "123456"));

        RegraNegocioException erro = assertThrows(RegraNegocioException.class,
                () -> dao.inserir(new Secretaria(0, "Segunda", email.toUpperCase(), "123456")));
        assertEquals("Já existe um usuário com este e-mail.", erro.getMessage());
    }

    @Test
    @DisplayName("RF05: buscarPorEmail ignora maiúsculas e autenticar confere a senha")
    void buscarPorEmailEAutenticar() {
        String email = emailUnico();
        inserir(new Secretaria(0, "Sec. JUnit", email, "minhaSenha"));

        assertTrue(dao.buscarPorEmail(email.toUpperCase()).isPresent());
        assertTrue(dao.autenticar(email, "minhaSenha").isPresent());
        assertTrue(dao.autenticar(email, "errada").isEmpty());
    }

    @Test
    @DisplayName("RF05: excluir remove o usuário")
    void excluir() {
        int id = inserir(new Secretaria(0, "Sec. JUnit", emailUnico(), "123456")).getId();
        dao.excluir(id);
        assertTrue(dao.buscarPorId(id).isEmpty());
    }

    @Test
    @DisplayName("RF05: listarTodos traz os usuários criados")
    void listarTodos() {
        int id = inserir(new Secretaria(0, "Sec. JUnit", emailUnico(), "123456")).getId();
        assertTrue(dao.listarTodos().stream().anyMatch(u -> u.getId() == id));
    }
}
