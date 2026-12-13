cmake_minimum_required(VERSION 3.22.1)
project(ainuxpty C)

add_library(ainuxpty SHARED ainux_pty.c)
target_compile_options(ainuxpty PRIVATE -Wall -Wextra -O2)
