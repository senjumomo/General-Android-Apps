// Just enough of Arduino to compile arduino-heatpumpir on a PC.
#pragma once
#include <stdint.h>
#include <stddef.h>
#include <stdio.h>
#include <string.h>
#include <stdlib.h>
#define PROGMEM
#define PSTR(s) (s)
#define F(s) (s)
#define pgm_read_byte(p) (*(const uint8_t *)(p))
#define pgm_read_byte_near(p) (*(const uint8_t *)(p))
#define memcpy_P memcpy
#define strcmp_P strcmp
#define sprintf_P sprintf
#define bitRead(v, b) (((v) >> (b)) & 1)
#define bitWrite(v, b, x) ((x) ? ((v) |= (1UL << (b))) : ((v) &= ~(1UL << (b))))
typedef bool boolean;
typedef uint8_t byte;
inline void delay(uint32_t) {}
