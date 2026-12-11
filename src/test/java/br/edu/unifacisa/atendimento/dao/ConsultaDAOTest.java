package br.edu.unifacisa.atendimento.dao;

import br.edu.unifacisa.atendimento.exception.RegraNegocioException;
import br.edu.unifacisa.atendimento.model.Consulta;
import br.edu.unifacisa.atendimento.model.Medico;
import br.edu.unifacisa.atendimento.model.Paciente;
import br.edu.unifacisa.atendimento.model.StatusConsulta;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Testa o ConsultaDAO contra o banco MySQL, incluindo o JOIN e o UNIQUE do horário.
 * Cria um médico, um paciente e as consultas próprios e apaga tudo no fim.
 */
class ConsultaDAOTest {

    private final UsuarioDAO usuarioDAO = new UsuarioDAO();
    private final ConsultaDAO consultaDAO = new ConsultaDAO();

    private Medico medico;
    private Paciente paciente;
    private LocalDateTime horario;

    @BeforeEach
    void preparar() {
        medico = new Medico(0, "Dr. JUnit", "junit-" + UUID.randomUUID() + "@teste.com",
                "123456", "CRM-T 9", "Testes");
        usuarioDAO.inserir(medico);
        paciente = new Paciente(0, "Paciente JUnit", "junit-" + UUID.randomUUID() + "@teste.com",
                "123456", null, null);
        usuarioDAO.inserir(paciente);
        // um horário no futuro distante, sorteado para não coincidir com outro teste
        horario = LocalDateTime.of(2099, 1, 1, 8, 0)
                .plusMinutes(ThreadLocalRandom.current().nextInt(0, 500_000));
    }

    @AfterEach
    void limpar() {
        // primeiro as consultas, depois os usuários (por causa da chave estrangeira)
        consultaDAO.listarPorMedico(medico.getId()).forEach(c -> consultaDAO.excluir(c.getId()));
        usuarioDAO.excluir(medico.getId());
        usuarioDAO.excluir(paciente.getId());
    }

    @Test
    @DisplayName("RF06/RF07: inserir e listar por médico, paciente e data montam os objetos com JOIN")
    void inserirEListar() {
        Consulta consulta = consultaDAO.inserir(new Consulta(paciente, medico, horario));
        assertTrue(consulta.getId() > 0);

        List<Consulta> doMedico = consultaDAO.listarPorMedico(medico.getId());
        assertEquals(1, doMedico.size());
        Consulta lida = doMedico.get(0);
        assertEquals("Paciente JUnit", lida.getPaciente().getNome());
        assertEquals("Dr. JUnit", lida.getMedico().getNome());
        assertEquals("CRM-T 9", lida.getMedico().getCrm());
        assertEquals(horario, lida.getDataHora());
        assertEquals(StatusConsulta.AGENDADA, lida.getStatus());

        assertEquals(1, consultaDAO.listarPorPaciente(paciente.getId()).size());
        assertTrue(consultaDAO.listarPorData(horario.toLocalDate()).stream()
                .anyMatch(c -> c.getId() == consulta.getId()));
    }

    @Test
    @DisplayName("RN04: o UNIQUE do banco é a segunda barreira contra horário repetido")
    void horarioRepetidoNoBanco() {
        consultaDAO.inserir(new Consulta(paciente, medico, horario));
        assertTrue(consultaDAO.existeConsultaNoHorario(medico.getId(), horario));

        RegraNegocioException erro = assertThrows(RegraNegocioException.class,
                () -> consultaDAO.inserir(new Consulta(paciente, medico, horario)));
        assertEquals("O médico já tem uma consulta neste horário.", erro.getMessage());
    }

    @Test
    @DisplayName("RF06: atualizar grava a nova situação e as observações")
    void atualizarSituacao() {
        Consulta consulta = consultaDAO.inserir(new Consulta(paciente, medico, horario));
        consulta.registrarAtendimento(medico, "Tudo certo.");
        consultaDAO.atualizar(consulta);

        Consulta lida = consultaDAO.buscarPorId(consulta.getId()).orElseThrow();
        assertEquals(StatusConsulta.REALIZADA, lida.getStatus());
        assertEquals("Tudo certo.", lida.getObservacoes());
    }

    @Test
    @DisplayName("Excluir usuário com consultas é recusado com mensagem clara")
    void naoExcluiUsuarioComConsultas() {
        consultaDAO.inserir(new Consulta(paciente, medico, horario));
        RegraNegocioException erro = assertThrows(RegraNegocioException.class,
                () -> usuarioDAO.excluir(paciente.getId()));
        assertEquals("Não é possível excluir: o usuário tem consultas registradas.", erro.getMessage());
    }
}
