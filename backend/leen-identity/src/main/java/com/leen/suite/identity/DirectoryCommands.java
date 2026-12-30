package com.leen.suite.identity;

/** 组织写入用例的业务参数，不依赖 HTTP 绑定或持久层注解。 */
final class DirectoryCommands {

    private DirectoryCommands() {}

    record Rename(long id, String name, long version) {
        Rename {
            name = name.strip();
        }
    }

    record Registration(String username, String password, String role, long departmentId) {
        @Override
        public String toString() {
            return "Registration[已隐藏]";
        }
    }
}
