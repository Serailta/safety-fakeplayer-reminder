package com.wong.safety;

import java.util.UUID;

/** 假人任务的纯组织容器；任务本身仍保存在 fakePlayerTasks 中。 */
final class FakePlayerTaskGroup {
    public String id = UUID.randomUUID().toString();
    public String name = "";

    FakePlayerTaskGroup copy() {
        FakePlayerTaskGroup copy = new FakePlayerTaskGroup();
        copy.id = id;
        copy.name = name;
        return copy;
    }
}
