package cn.syo.domain.strategy.service.rule.tree;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * @author syo
 * @description 规则树节点
 * @date 2026-12-05 09:45
 */
public abstract class RuleNode<T, U> {

    /**
     * 节点分支
     */
    @Setter
    @Getter
    protected List<RuleLine<T, U>> lines = new ArrayList<>();

    public abstract U execute(T matter);

    public void addLine(RuleLine<T, U> line) {
        this.lines.add(line);
    }
}
