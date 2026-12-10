cmake_minimum_required(VERSION 3.22)
project(blanccore C)

add_library(blanccore SHARED jvm_launcher.c)

find_library(log-lib log)
target_link_libraries(blanccore ${log-lib} dl)
