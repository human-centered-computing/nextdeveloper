package org.hcc.nextdeveloper.service.application;
import java.sql.Timestamp;
import java.time.Instant;
import org.hcc.nextdeveloper.service.persistence.TaskJdbcRepository;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DeliveryCheckpoint {
    private final TaskJdbcRepository tasks;
    private final JdbcClient jdbc;
    public DeliveryCheckpoint(TaskJdbcRepository tasks,JdbcClient jdbc) {this.tasks=tasks;this.jdbc=jdbc;}
    @Transactional
    public void claim(String task,String operation) {
        tasks.lockForMutation(task);
        int count=jdbc.sql("UPDATE delivery_tasks SET busy=TRUE,busy_operation=:operation,busy_owner=:owner,updated_at=:at WHERE task_id=:task AND busy=FALSE")
            .param("owner",DeliveryLease.OWNER).param("operation",operation).param("task",task).param("at",Timestamp.from(Instant.now())).update();
        if(count!=1) throw new DomainRuleException(ErrorCode.CONFLICTING_REPLAY,"Another action or interrupted action requires reconciliation");
    }
    @Transactional
    public boolean recover(String task) {
        tasks.lockForMutation(task);
        var state=jdbc.sql("SELECT * FROM delivery_tasks WHERE task_id=:task").param("task",task).query().singleRow();
        if(Boolean.TRUE.equals(state.get("busy")) && DeliveryLease.OWNER.equals(state.get("busy_owner"))
            || Boolean.TRUE.equals(state.get("candidate_busy")) && DeliveryLease.OWNER.equals(state.get("candidate_owner")))
            throw new DomainRuleException(ErrorCode.CONFLICTING_REPLAY,"Work is still owned by this running API process");
        boolean interruptedCandidate=Boolean.TRUE.equals(state.get("candidate_busy"));
        jdbc.sql("UPDATE delivery_tasks SET busy=TRUE,busy_owner=:owner,busy_operation='RECONCILE',candidate_busy=FALSE,candidate_owner=NULL WHERE task_id=:task")
            .param("owner",DeliveryLease.OWNER).param("task",task).update();
        return interruptedCandidate;
    }
}
