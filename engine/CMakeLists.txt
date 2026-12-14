cmake_minimum_required(VERSION 3.24)

# OrcaSlicer's libslic3r engine and its upstream Catch2 test suites for Android.
#
# This file is the Android counterpart of upstream's top-level CMakeLists.txt:
# global compile settings and package discovery are mirrored from it, while the
# libslic3r source list is read from upstream at configure time. Dependencies
# come from the prefix produced by engine/deps.

project(OrcinusEngine LANGUAGES C CXX)

if(NOT ANDROID)
    message(FATAL_ERROR "Configure with engine/cmake/android-arm64.toolchain.cmake")
endif()

get_filename_component(ORCA_UPSTREAM_DIR "${CMAKE_CURRENT_LIST_DIR}/../upstream/OrcaSlicer" ABSOLUTE)
set(LIBDIR "${ORCA_UPSTREAM_DIR}/src")
set(LIBDIR_BIN "${CMAKE_CURRENT_BINARY_DIR}/src")

option(ENGINE_BUILD_TESTS "Build OrcaSlicer's libslic3r and fff_print test suites" ON)
set(ENGINE_DEVICE_TEST_DIR "/data/local/tmp/orca-engine-tests" CACHE STRING "Device directory that receives the test executables and data")

list(APPEND CMAKE_MODULE_PATH "${ORCA_UPSTREAM_DIR}/cmake/modules" "${CMAKE_CURRENT_LIST_DIR}/cmake")
include("${ORCA_UPSTREAM_DIR}/version.inc")
include(OrcaSourceLists)

# ---------------------------------------------------------------------------
# Compile settings mirrored from upstream CMakeLists.txt (GCC/Clang branches).
# ---------------------------------------------------------------------------
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(SLIC3R_STATIC ON)
set(IS_CROSS_COMPILE TRUE)

add_compile_definitions("BBL_RELEASE_TO_PUBLIC=$<CONFIG:Release>")
add_compile_options(-fsigned-char)
add_compile_definitions("$<IF:$<CONFIG:Debug>,DEBUG,NDEBUG>")
string(APPEND CMAKE_CXX_FLAGS " -Wall -Wno-reorder")
add_compile_options(
    -Werror=return-type
    -Wno-unused-function
    -Wno-unused-variable
    -Wno-unused-but-set-variable
    -Wno-unused-label
    -Wno-unused-local-typedefs
    -Wno-sign-compare
    -Wno-misleading-indentation
    -Wno-switch
    -Wno-ignored-attributes
    -Wno-deprecated-declarations
    -Wno-error=enum-constexpr-conversion
)
include_directories(SYSTEM "${LIBDIR}")
add_definitions(-DwxUSE_UNICODE -D_UNICODE -DUNICODE -DWXINTL_NO_GETTEXT_MACRO -DwxNO_UNSAFE_WXSTRING_CONV)

# Upstream reads the short hash from git; the pinned commit is recorded in the lock file.
file(READ "${CMAKE_CURRENT_LIST_DIR}/../upstream/orca.lock.json" orca_lock)
string(JSON orca_commit GET "${orca_lock}" commit)
string(SUBSTRING "${orca_commit}" 0 7 GIT_COMMIT_HASH)
add_definitions("-DGIT_COMMIT_HASH=\"${GIT_COMMIT_HASH}\"")

function(slic3r_remap_configs targets from_Cfg to_Cfg)
    # Only needed by multi-configuration MSVC builds upstream.
endfunction()

# ---------------------------------------------------------------------------
# Packages, as found by upstream CMakeLists.txt.
# ---------------------------------------------------------------------------
if(POLICY CMP0167)
    cmake_policy(SET CMP0167 NEW)
endif()
set(Boost_USE_STATIC_LIBS ON)
find_package(Boost 1.83.0 REQUIRED COMPONENTS system filesystem thread log log_setup locale regex chrono atomic date_time iostreams program_options nowide)
find_package(Eigen3 5.0.1 REQUIRED)

add_library(boost_libs INTERFACE)
add_library(boost_headeronly INTERFACE)
target_include_directories(boost_headeronly SYSTEM INTERFACE ${Boost_INCLUDE_DIRS})
target_link_libraries(boost_libs INTERFACE boost_headeronly ${Boost_LIBRARIES})

set(TBB_STATIC 1)
find_package(TBB REQUIRED)
find_package(OpenSSL REQUIRED)
find_package(ZLIB REQUIRED)
find_package(EXPAT 2.10.0 REQUIRED)
find_package(PNG REQUIRED)
find_package(cereal REQUIRED)
if(NOT TARGET cereal::cereal)
    set_target_properties(cereal PROPERTIES IMPORTED_GLOBAL TRUE)
    add_library(cereal::cereal ALIAS cereal)
else()
    set_target_properties(cereal::cereal PROPERTIES IMPORTED_GLOBAL TRUE)
endif()
find_package(NLopt 1.4 REQUIRED)
find_package(libnoise REQUIRED)

set(CGAL_DO_NOT_WARN_ABOUT_CMAKE_BUILD_TYPE ON CACHE BOOL "" FORCE)
# As in upstream libslic3r: CGAL's config resets policies, so its Boost lookup
# takes CMP0167 from the default.
set(CMAKE_POLICY_DEFAULT_CMP0167 NEW)
find_package(CGAL 6.2 REQUIRED)
find_package(assimp REQUIRED)
unset(CMAKE_POLICY_DEFAULT_CMP0167)
find_package(JPEG REQUIRED)
# draco installs its config as "draco"; on case-sensitive hosts upstream's
# "Draco" request resolves through the same file.
find_package(draco REQUIRED CONFIG)
# OCCT installs its package in lib/cmake/occt, which a search by the package
# name does not reach; upstream libslic3r points at it the same way.
foreach(prefix IN LISTS CMAKE_PREFIX_PATH)
    if(NOT OpenCASCADE_DIR AND EXISTS "${prefix}/lib/cmake/occt/OpenCASCADEConfig.cmake")
        set(OpenCASCADE_DIR "${prefix}/lib/cmake/occt")
    endif()
endforeach()
find_package(OpenCASCADE REQUIRED)
# OpenCV's Android build installs its package under sdk/native/jni of the prefix.
foreach(prefix IN LISTS CMAKE_PREFIX_PATH)
    if(NOT OpenCV_DIR AND EXISTS "${prefix}/sdk/native/jni/OpenCVConfig.cmake")
        set(OpenCV_DIR "${prefix}/sdk/native/jni")
    endif()
endforeach()
find_package(OpenCV REQUIRED core)

# Upstream's own bundled libraries. Only targets that libslic3r and the tests
# link are built; GUI-only entries such as imgui and hidapi stay unused.
add_subdirectory("${ORCA_UPSTREAM_DIR}/deps_src" "${CMAKE_CURRENT_BINARY_DIR}/deps_src" EXCLUDE_FROM_ALL)

# ---------------------------------------------------------------------------
# libslic3r: upstream source list minus explicit Android exclusions.
# ---------------------------------------------------------------------------
set(LIBSLIC3R_DIR "${LIBDIR}/libslic3r")
set(LIBSLIC3R_CMAKE "${LIBSLIC3R_DIR}/CMakeLists.txt")

orca_read_cmake_list("${LIBSLIC3R_CMAKE}" "set\\(lisbslic3r_sources" libslic3r_sources)
orca_exclude_sources(
    libslic3r_sources
    # SLA hollowing requires OpenVDB; SLA printing is outside the Android scope.
    SLA/Hollowing.cpp
)
list(TRANSFORM libslic3r_sources PREPEND "${LIBSLIC3R_DIR}/")

# Fixes OrcaSlicer made after the submodule's version, each a patch over one
# libslic3r source (patches/libslic3r-*.patch, paths relative to
# src/libslic3r, see README.md). The file is copied into the build tree with
# LF line endings, patched there and compiled instead of the upstream one; its
# includes still resolve through LIBSLIC3R_DIR. The copy is redone whenever
# the upstream file or the patch changes, and a patch that no longer applies
# stops the configure: OrcaSlicer has the fix, and the patch goes.
find_package(Git REQUIRED)
set(LIBSLIC3R_PATCHED_DIR "${CMAKE_CURRENT_BINARY_DIR}/libslic3r-patched")
function(orca_patch_libslic3r_source source patch)
    set(upstream "${LIBSLIC3R_DIR}/${source}")
    set(patched "${LIBSLIC3R_PATCHED_DIR}/${source}")
    get_filename_component(patch_name "${patch}" NAME)
    file(READ "${upstream}" content)
    string(REPLACE "\r\n" "\n" content "${content}")
    file(READ "${patch}" patch_text)
    string(REPLACE "\r\n" "\n" patch_text "${patch_text}")
    string(SHA256 stamp "${content}${patch_text}")
    set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS "${upstream}" "${patch}")
    set(stamp_file "${patched}.stamp")
    set(previous_stamp "")
    if(EXISTS "${stamp_file}")
        file(READ "${stamp_file}" previous_stamp)
    endif()
    if(NOT previous_stamp STREQUAL stamp)
        file(WRITE "${patched}" "${content}")
        file(WRITE "${LIBSLIC3R_PATCHED_DIR}/${patch_name}" "${patch_text}")
        # The ceiling keeps git from treating the copy as part of this repository.
        execute_process(
            COMMAND "${CMAKE_COMMAND}" -E env "GIT_CEILING_DIRECTORIES=${CMAKE_CURRENT_BINARY_DIR}"
                "${GIT_EXECUTABLE}" apply --verbose "${LIBSLIC3R_PATCHED_DIR}/${patch_name}"
            WORKING_DIRECTORY "${LIBSLIC3R_PATCHED_DIR}"
            RESULT_VARIABLE patch_result
        )
        if(NOT patch_result EQUAL 0)
            message(FATAL_ERROR "patches/${patch_name} does not apply to ${upstream}; remove it if OrcaSlicer already has the fix")
        endif()
        file(WRITE "${stamp_file}" "${stamp}")
    endif()
    list(FIND libslic3r_sources "${upstream}" index)
    if(index EQUAL -1)
        message(FATAL_ERROR "patches/${patch_name}: ${source} is no longer a libslic3r source")
    endif()
    list(REMOVE_AT libslic3r_sources ${index})
    list(INSERT libslic3r_sources ${index} "${patched}")
    set(libslic3r_sources "${libslic3r_sources}" PARENT_SCOPE)
endfunction()

orca_read_cmake_list("${LIBSLIC3R_CMAKE}" "add_library\\(libslic3r_cgal STATIC" libslic3r_cgal_sources)
list(TRANSFORM libslic3r_cgal_sources PREPEND "${LIBSLIC3R_DIR}/")

orca_read_cmake_list("${LIBSLIC3R_CMAKE}" "set\\(OCCT_LIBS" OCCT_LIBS)

if(NOT DEFINED ORCA_CHECK_GCODE_PLACEHOLDERS)
    set(ORCA_CHECK_GCODE_PLACEHOLDERS "0")
endif()
set(LIBSLIC3R_GENERATED_DIR "${CMAKE_CURRENT_BINARY_DIR}/libslic3r")
configure_file("${LIBSLIC3R_DIR}/libslic3r_version.h.in" "${LIBSLIC3R_GENERATED_DIR}/libslic3r_version.h" @ONLY)

add_library(libslic3r STATIC ${libslic3r_sources} "${LIBSLIC3R_GENERATED_DIR}/libslic3r_version.h")

add_library(libslic3r_cgal STATIC ${libslic3r_cgal_sources})
target_include_directories(libslic3r_cgal PRIVATE "${LIBSLIC3R_GENERATED_DIR}")
# Lets CGAL algorithms given CGAL::Parallel_if_available_tag run on TBB.
target_compile_definitions(libslic3r_cgal PRIVATE CGAL_LINKED_WITH_TBB)
target_link_libraries(libslic3r_cgal PRIVATE CGAL::CGAL admesh libigl mcut boost_libs TBB::tbb)

target_compile_definitions(libslic3r PUBLIC -DUSE_TBB -DTBB_USE_CAPTURED_EXCEPTION=0)
# CGAL changes Kd_tree's member layout when TBB is enabled; every consumer
# matches libslic3r_cgal, as upstream does.
target_compile_definitions(libslic3r PUBLIC CGAL_LINKED_WITH_TBB)
target_include_directories(libslic3r PRIVATE "${LIBSLIC3R_DIR}" "${LIBSLIC3R_DIR}/TextureToColor" PUBLIC "${LIBSLIC3R_GENERATED_DIR}")
target_include_directories(libslic3r SYSTEM PUBLIC ${EXPAT_INCLUDE_DIRS} ${OpenCASCADE_INCLUDE_DIR})

# Same link interface as upstream.
target_link_libraries(
    libslic3r
    PUBLIC
        Eigen3::Eigen
        admesh
        libigl
        libnest2d
        miniz
        opencv_world
        assimp::assimp
    PRIVATE
        ${CMAKE_DL_LIBS}
        ${EXPAT_LIBRARIES}
        ${OCCT_LIBS}
        boost_libs
        cereal::cereal
        Clipper2
        draco::draco
        glu-libtess
        JPEG::JPEG
        libslic3r_cgal
        mcut
        noise::noise
        PNG::PNG
        qhull
        qoi
        semver
        TBB::tbb
        TBB::tbbmalloc
        ZLIB::ZLIB
        OpenSSL::Crypto
)

# Upstream force-includes pchheader.hpp into every libslic3r translation unit.
target_precompile_headers(libslic3r PRIVATE "${LIBSLIC3R_DIR}/pchheader.hpp")

# ---------------------------------------------------------------------------
# libvgcode: OrcaSlicer's G-code viewer, in its OpenGL ES variant. The engine
# converts toolpaths for it; the app process draws them with it.
#
# OrcaSlicer never builds that variant, and it does not compile upstream, so
# the sources are copied into the build tree with LF line endings and patched
# there (patches/libvgcode-opengl-es.patch, see README.md). The copy is redone
# whenever the upstream sources or the patch change.
# ---------------------------------------------------------------------------
set(LIBVGCODE_UPSTREAM_DIR "${LIBDIR}/libvgcode")
set(LIBVGCODE_PATCH "${CMAKE_CURRENT_LIST_DIR}/patches/libvgcode-opengl-es.patch")
# The copy lies in libvgcode/ of its own folder, so that code including
# "libvgcode/include/..." from LIBVGCODE_PATCHED_ROOT sees the patched API.
set(LIBVGCODE_PATCHED_ROOT "${CMAKE_CURRENT_BINARY_DIR}/libvgcode-patched")
set(LIBVGCODE_SOURCE_DIR "${LIBVGCODE_PATCHED_ROOT}/libvgcode")
file(GLOB_RECURSE libvgcode_upstream_files LIST_DIRECTORIES false RELATIVE "${LIBVGCODE_UPSTREAM_DIR}" "${LIBVGCODE_UPSTREAM_DIR}/*")
list(SORT libvgcode_upstream_files)
set(libvgcode_inputs "")
foreach(file IN LISTS libvgcode_upstream_files)
    file(SHA256 "${LIBVGCODE_UPSTREAM_DIR}/${file}" file_hash)
    string(APPEND libvgcode_inputs "${file} ${file_hash}
")
endforeach()
file(READ "${LIBVGCODE_PATCH}" libvgcode_patch_text)
string(REPLACE "
" "
" libvgcode_patch_text "${libvgcode_patch_text}")
string(SHA256 libvgcode_stamp "${libvgcode_inputs}${libvgcode_patch_text}")
set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS "${LIBVGCODE_PATCH}")
set(libvgcode_stamp_file "${LIBVGCODE_PATCHED_ROOT}.stamp")
set(libvgcode_previous_stamp "")
if(EXISTS "${libvgcode_stamp_file}")
    file(READ "${libvgcode_stamp_file}" libvgcode_previous_stamp)
endif()
if(NOT libvgcode_previous_stamp STREQUAL libvgcode_stamp)
    file(REMOVE_RECURSE "${LIBVGCODE_SOURCE_DIR}")
    foreach(file IN LISTS libvgcode_upstream_files)
        file(READ "${LIBVGCODE_UPSTREAM_DIR}/${file}" content)
        string(REPLACE "
" "
" content "${content}")
        file(WRITE "${LIBVGCODE_SOURCE_DIR}/${file}" "${content}")
    endforeach()
    file(WRITE "${CMAKE_CURRENT_BINARY_DIR}/libvgcode-opengl-es.patch" "${libvgcode_patch_text}")
    # The ceiling keeps git from treating the copy as part of this repository.
    execute_process(
        COMMAND "${CMAKE_COMMAND}" -E env "GIT_CEILING_DIRECTORIES=${CMAKE_CURRENT_BINARY_DIR}"
            "${GIT_EXECUTABLE}" apply --verbose "${CMAKE_CURRENT_BINARY_DIR}/libvgcode-opengl-es.patch"
        WORKING_DIRECTORY "${LIBVGCODE_SOURCE_DIR}"
        RESULT_VARIABLE libvgcode_patch_result
    )
    if(NOT libvgcode_patch_result EQUAL 0)
        message(FATAL_ERROR "patches/libvgcode-opengl-es.patch does not apply to ${LIBVGCODE_UPSTREAM_DIR}")
    endif()
    file(WRITE "${libvgcode_stamp_file}" "${libvgcode_stamp}")
endif()
set(SLIC3R_OPENGL_ES ON)
add_subdirectory("${LIBVGCODE_SOURCE_DIR}" "${CMAKE_CURRENT_BINARY_DIR}/libvgcode" EXCLUDE_FROM_ALL)
# glad's GLES loader takes eglGetProcAddress from the system EGL headers.
target_compile_definitions(libvgcode PRIVATE GLAD_GLES2_USE_SYSTEM_EGL=1)
find_library(egl_library EGL REQUIRED)
find_library(gles3_library GLESv3 REQUIRED)
target_link_libraries(libvgcode PUBLIC ${egl_library} ${gles3_library})

# ---------------------------------------------------------------------------
# JNI libraries of the Android app (:render:gcode, :render:scene and :slicing:native).
# ---------------------------------------------------------------------------
add_subdirectory("${CMAKE_CURRENT_LIST_DIR}/../render/gcode/src/main/cpp" "${CMAKE_CURRENT_BINARY_DIR}/toolpaths")
add_subdirectory("${CMAKE_CURRENT_LIST_DIR}/../render/scene/src/main/cpp" "${CMAKE_CURRENT_BINARY_DIR}/scene")
add_subdirectory("${CMAKE_CURRENT_LIST_DIR}/../slicing/native/src/main/cpp" "${CMAKE_CURRENT_BINARY_DIR}/jni")

# ---------------------------------------------------------------------------
# Upstream Catch2 suites, run on the device through scripts/engine-test.ps1.
# ---------------------------------------------------------------------------
if(ENGINE_BUILD_TESTS)
    set(ORCA_TESTS_DIR "${ORCA_UPSTREAM_DIR}/tests")
    add_subdirectory("${ORCA_TESTS_DIR}/catch2" "${CMAKE_CURRENT_BINARY_DIR}/tests/catch2")

    # Replacements for the helpers defined in upstream tests/CMakeLists.txt:
    # data lives on the device, and tests are discovered by the device runner.
    add_library(test_common INTERFACE)
    # The vendor profiles are where scripts/engine-test.ps1 unpacks the resources.
    target_compile_definitions(test_common INTERFACE TEST_DATA_DIR=R"\(${ENGINE_DEVICE_TEST_DIR}/data\)"
                               PROFILES_DIR=R"\(${ENGINE_DEVICE_TEST_DIR}/orca/resources/profiles\)" CATCH_CONFIG_FAST_COMPILE)
    target_include_directories(test_common INTERFACE "${ORCA_TESTS_DIR}" "${LIBDIR}")
    function(orcaslicer_copy_test_dlls)
    endfunction()
    function(orcaslicer_discover_tests TARGET)
    endfunction()

    add_subdirectory("${ORCA_TESTS_DIR}/libslic3r" "${CMAKE_CURRENT_BINARY_DIR}/tests/libslic3r")
    add_subdirectory("${ORCA_TESTS_DIR}/fff_print" "${CMAKE_CURRENT_BINARY_DIR}/tests/fff_print")

    # The app's facade over the engine: bundled profiles, slicing, cancellation.
    add_executable(orca_engine_adapter_tests "${CMAKE_CURRENT_LIST_DIR}/../slicing/native/src/test/cpp/orca_engine_adapter_tests.cpp")
    target_link_libraries(orca_engine_adapter_tests PRIVATE orca_engine_adapter orcinus_toolpaths_file boost_libs Catch2::Catch2WithMain)
    target_compile_definitions(orca_engine_adapter_tests PRIVATE ENGINE_DEVICE_TEST_DIR="${ENGINE_DEVICE_TEST_DIR}")
    set_target_properties(orca_engine_adapter_tests PROPERTIES RUNTIME_OUTPUT_DIRECTORY "${CMAKE_CURRENT_BINARY_DIR}/tests/orca_engine_adapter")

    # The 3D view's tree of large meshes against trying every triangle.
    add_executable(orcinus_mesh_tree_tests "${CMAKE_CURRENT_LIST_DIR}/../render/scene/src/test/cpp/mesh_tree_tests.cpp")
    target_link_libraries(orcinus_mesh_tree_tests PRIVATE orcinus_mesh_tree Catch2::Catch2WithMain)
    target_compile_options(orcinus_mesh_tree_tests PRIVATE -ffp-contract=off)
    set_target_properties(orcinus_mesh_tree_tests PROPERTIES RUNTIME_OUTPUT_DIRECTORY "${CMAKE_CURRENT_BINARY_DIR}/tests/orcinus_mesh_tree")

    # Slices one model through the facade for the comparison with desktop OrcaSlicer.
    add_executable(orca_engine_slice "${CMAKE_CURRENT_LIST_DIR}/../slicing/native/src/test/cpp/orca_engine_slice.cpp")
    target_link_libraries(orca_engine_slice PRIVATE orca_engine_adapter)
    set_target_properties(orca_engine_slice PROPERTIES RUNTIME_OUTPUT_DIRECTORY "${CMAKE_CURRENT_BINARY_DIR}/tests/golden")
endif()
