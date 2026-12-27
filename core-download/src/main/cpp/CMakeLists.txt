cmake_minimum_required(VERSION 3.22.1)
project(hyprtube_lame C)

set(LAME_SOURCES
    lame/bitstream.c
    lame/encoder.c
    lame/fft.c
    lame/gain_analysis.c
    lame/id3tag.c
    lame/lame.c
    lame/newmdct.c
    lame/presets.c
    lame/psymodel.c
    lame/quantize.c
    lame/quantize_pvt.c
    lame/reservoir.c
    lame/set_get.c
    lame/tables.c
    lame/takehiro.c
    lame/util.c
    lame/vbrquantize.c
    lame/VbrTag.c
    lame/version.c
    lame_jni.c
)

add_library(hyprtube_lame SHARED ${LAME_SOURCES})

target_include_directories(hyprtube_lame PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
    ${CMAKE_CURRENT_SOURCE_DIR}/lame
)

target_compile_definitions(hyprtube_lame PRIVATE
    HAVE_CONFIG_H=1
)

target_compile_options(hyprtube_lame PRIVATE
    -O3
    -fPIC
    -Wno-deprecated-declarations
    -Wno-tautological-pointer-compare
    -Wno-unused-variable
    -Wno-unused-function
    -Wno-sign-compare
    -Wno-absolute-value
)

target_link_options(hyprtube_lame PRIVATE
    "-Wl,-z,max-page-size=16384"
)

target_link_libraries(hyprtube_lame m)
