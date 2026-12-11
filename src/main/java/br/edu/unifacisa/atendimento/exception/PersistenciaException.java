package br.edu.unifacisa.atendimento.exception;

import java.sql.SQLException;

/**
 * Lançada quando o banco de dados falha (conexão caiu, erro de SQL...).
 * Embrulha a SQLException original como causa, mas a mensagem mostrada ao
 * usuário é só uma frase em português, sem o SQL nem detalhes internos (RN08).
 */
public class PersistenciaException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public PersistenciaException(String mensagem, SQLException causa) {
        super(mensagem, causa);
    }
}
